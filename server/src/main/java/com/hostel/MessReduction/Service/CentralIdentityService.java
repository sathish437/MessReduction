package com.hostel.MessReduction.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Read-only view of the central GCESHostel identity tables
 * (users, students, staffs, staff_app_roles).
 *
 * GCESHostel is the only place accounts, passwords and responsibilities are
 * managed (from GCESOffice). MessReduction verifies credentials against
 * users.password and reads a staff member's MESS_REDUCTION responsibilities
 * from staff_app_roles; it never writes to these tables.
 *
 * Uses the dedicated read-only pool when HOSTEL_DATABASE_URL is set,
 * otherwise the main datasource (MessReduction tables living in hosteldb).
 */
@Service
public class CentralIdentityService {

    private static final Logger logger = LoggerFactory.getLogger(CentralIdentityService.class);
    public static final String APP = "MESS_REDUCTION";

    public record CentralUser(
            String id,
            String name,
            Long registerNumber,
            String email,
            String passwordHash,
            String role,
            boolean enabled,
            LocalDateTime disabledUntil,
            String disableReason,
            boolean profileComplete,
            boolean student,
            boolean staff,
            String dept,
            Integer year,
            String gender
    ) {}

    /** One MESS_REDUCTION responsibility: DEPUTY_WARDEN | WARDEN | OFFICE | ADMIN with its scope. */
    public record Assignment(String role, String gender, Integer year) {}

    /**
     * The hostel office administrator account (GCES Office) is Mess Reduction's administrator
     * and hostel office without a separate assignment, so opening Mess Reduction from GCES
     * Office signs them straight in. Every other staff member needs responsibilities assigned
     * in GCES Office (staff_app_roles).
     */
    static final String OFFICE_ADMIN_ROLE = "STAFF_ADMIN";
    static final List<String> OFFICE_ADMIN_RESPONSIBILITIES = List.of("ADMIN", "OFFICE");

    /** The assigned responsibilities, plus those the hostel office administrator always holds. */
    static List<Assignment> withOfficeAdmin(String centralRole, List<Assignment> assigned) {
        if (!OFFICE_ADMIN_ROLE.equalsIgnoreCase(centralRole == null ? "" : centralRole.trim())) return assigned;
        List<Assignment> all = new java.util.ArrayList<>(assigned);
        for (String role : OFFICE_ADMIN_RESPONSIBILITIES) {
            Assignment a = new Assignment(role, null, null);
            if (all.stream().noneMatch(x -> role.equalsIgnoreCase(x.role()))) all.add(a);
        }
        return all;
    }

    private static final String USER_SELECT = """
            SELECT u.id, u.name, u.register_number, u.email, u.password, u.role, u.is_enabled,
                   u.disabled_until, u.disable_reason, u.is_profile_complete,
                   (s.user_id IS NOT NULL) AS is_student, (st.user_id IS NOT NULL) AS is_staff,
                   s.dept, s.year, s.gender
            FROM users u
            LEFT JOIN students s ON s.user_id = u.id
            LEFT JOIN staffs st ON st.user_id = u.id
            """;

    private final JdbcTemplate jdbc;

    public CentralIdentityService(HostelDbReadService hostelDbReadService, DataSource dataSource) {
        JdbcTemplate dedicated = hostelDbReadService.getJdbcTemplate();
        this.jdbc = dedicated != null ? dedicated : new JdbcTemplate(dataSource);
    }

    /** True if the central identity tables (including GCESHostel V60 staff_app_roles) are reachable. */
    public boolean isAvailable() {
        try {
            Integer n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_name IN ('users', 'staff_app_roles')",
                    Integer.class);
            return n != null && n == 2;
        } catch (Exception e) {
            logger.warn("Central identity database not reachable: {}", e.getMessage());
            return false;
        }
    }

    public Optional<CentralUser> findById(String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        return jdbc.query(USER_SELECT + " WHERE u.id = ? LIMIT 1", this::mapUser, id.trim()).stream().findFirst();
    }

    /** Staff account by staff ID (users.id, case-insensitive) or email. */
    public Optional<CentralUser> findStaffByIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank() || identifier.length() > 255) return Optional.empty();
        String clean = identifier.trim();
        List<CentralUser> rows = jdbc.query(
                USER_SELECT + " WHERE st.user_id IS NOT NULL AND (LOWER(u.id) = LOWER(?) OR LOWER(u.email) = LOWER(?)) ORDER BY (LOWER(u.id) = LOWER(?)) DESC LIMIT 1",
                this::mapUser, clean, clean, clean);
        return rows.stream().findFirst();
    }

    /**
     * Enabled staff accounts (users.id) that hold the MessReduction responsibility of a
     * position: a deputy warden of one hostel and year, a warden of one year or of all years
     * (year null), the hostel office or the administrator. Empty when nobody holds it.
     */
    public List<String> holdersOf(String centralRole, String gender, Integer year) {
        if (centralRole == null) return List.of();
        StringBuilder sql = new StringBuilder("""
                SELECT DISTINCT r.user_id FROM staff_app_roles r JOIN users u ON u.id = r.user_id
                WHERE r.app = ? AND r.role = ? AND r.revoked_at IS NULL AND u.is_enabled = true
                  AND (u.disabled_until IS NULL OR u.disabled_until < now())""");
        List<Object> args = new java.util.ArrayList<>(List.of(APP, centralRole));
        switch (centralRole) {
            case "DEPUTY_WARDEN" -> {
                if (gender == null || year == null) return List.of();
                sql.append(" AND UPPER(r.gender) = ? AND r.year = ?");
                args.add(gender.toUpperCase(java.util.Locale.ROOT));
                args.add(year);
            }
            case "WARDEN" -> {
                if (year == null) {
                    sql.append(" AND (r.year IS NULL OR r.year = 0)");
                } else {
                    sql.append(" AND r.year = ?");
                    args.add(year);
                }
            }
            default -> { }
        }
        if (OFFICE_ADMIN_RESPONSIBILITIES.contains(centralRole)) {
            // The hostel office administrator holds these without an assignment (see above).
            sql.append("""
                     UNION SELECT u.id FROM users u
                    WHERE UPPER(u.role) = ? AND u.is_enabled = true
                      AND (u.disabled_until IS NULL OR u.disabled_until < now())""");
            args.add(OFFICE_ADMIN_ROLE);
        }
        sql.append(" ORDER BY 1");
        return jdbc.queryForList(sql.toString(), String.class, args.toArray());
    }

    /**
     * Every enabled staff account (users.id) with its MessReduction responsibilities now, the
     * hostel office administrator's included. Read fresh each time: a responsibility given,
     * revoked or replaced in GCES Office counts at once, signed in here or not.
     */
    public java.util.Map<String, List<Assignment>> activeStaffAssignments() {
        java.util.Map<String, List<Assignment>> people = new java.util.LinkedHashMap<>();
        java.util.Map<String, String> centralRoles = new java.util.HashMap<>();
        jdbc.query("""
                SELECT u.id, u.role AS central_role, r.role, r.gender, r.year
                FROM users u LEFT JOIN staff_app_roles r ON r.user_id = u.id AND r.app = ? AND r.revoked_at IS NULL
                WHERE u.is_enabled = true AND (u.disabled_until IS NULL OR u.disabled_until < now())
                  AND (r.user_id IS NOT NULL OR UPPER(u.role) = ?)
                ORDER BY u.id, r.role, r.gender, r.year""", (ResultSet rs) -> {
            String id = rs.getString("id");
            centralRoles.put(id, rs.getString("central_role"));
            List<Assignment> assigned = people.computeIfAbsent(id, k -> new java.util.ArrayList<>());
            if (rs.getString("role") == null) return;
            int y = rs.getInt("year");
            assigned.add(new Assignment(rs.getString("role"), rs.getString("gender"), rs.wasNull() ? null : y));
        }, APP, OFFICE_ADMIN_ROLE);
        people.replaceAll((id, assigned) -> withOfficeAdmin(centralRoles.get(id), assigned));
        return people;
    }

    /** A student's current year in the hostel records, by register number (changes on promotion). */
    public Optional<Integer> currentYearByRegisterNo(String registerNo) {
        if (registerNo == null || registerNo.isBlank()) return Optional.empty();
        return jdbc.query("""
                SELECT s.year FROM users u JOIN students s ON s.user_id = u.id
                WHERE TRIM(COALESCE(to_jsonb(u)->>'student_number', u.register_number::text)) = ? AND s.year IS NOT NULL LIMIT 1""",
                (rs, i) -> rs.getInt(1), registerNo.trim()).stream().findFirst();
    }

    /** Use the digit string on upgraded Hostel databases, and the legacy number during rollout. */
    public Optional<String> studentNumber(String userId) {
        return jdbc.query("""
                SELECT COALESCE(to_jsonb(u)->>'student_number', u.register_number::text)
                FROM users u JOIN students s ON s.user_id=u.id WHERE u.id=?
                """, (rs, i) -> rs.getString(1), userId).stream()
                .filter(java.util.Objects::nonNull).findFirst();
    }

    /** Active MessReduction responsibilities of a person. */
    public List<Assignment> activeAssignments(String userId) {
        List<Assignment> assigned = jdbc.query(
                "SELECT role, gender, year FROM staff_app_roles WHERE user_id = ? AND app = ? AND revoked_at IS NULL ORDER BY role, gender, year",
                (rs, i) -> {
                    int y = rs.getInt("year");
                    return new Assignment(rs.getString("role"), rs.getString("gender"), rs.wasNull() ? null : y);
                },
                userId, APP);
        String centralRole = jdbc.query("SELECT role FROM users WHERE id = ?", (rs, i) -> rs.getString(1), userId)
                .stream().findFirst().orElse(null);
        return withOfficeAdmin(centralRole, assigned);
    }

    /**
     * Why an account may not sign in right now, or null:
     * disabled, temporarily disabled, or first-time setup (own password) not done in GCESHostel.
     */
    public static String accountBlockReason(CentralUser user) {
        if (user == null) return "No GCES Hostel account found.";
        if (!user.enabled()) {
            return user.disableReason() != null && !user.disableReason().isBlank()
                    ? "Your GCES Hostel account is disabled: " + user.disableReason()
                    : "Your GCES Hostel account is disabled. Please contact the Hostel Office.";
        }
        if (user.disabledUntil() != null && user.disabledUntil().isAfter(LocalDateTime.now())) {
            return "Your GCES Hostel account is disabled until " + user.disabledUntil().toLocalDate() + ".";
        }
        if (!user.profileComplete()) {
            return "Complete your first-time setup (set your own password) in the GCES Hostel app or at gces-hostel.gces.net.in first, then sign in here with that password.";
        }
        return null;
    }

    /**
     * Short fingerprint of the password hash, embedded in MessReduction sessions:
     * when the password changes in GCESHostel, existing sessions stop matching.
     */
    public static String fingerprint(String passwordHash) {
        if (passwordHash == null || passwordHash.isEmpty()) return "";
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(passwordHash.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean fingerprintMatches(CentralUser user, String fp) {
        if (user == null || fp == null || fp.isEmpty()) return false;
        return MessageDigest.isEqual(
                fingerprint(user.passwordHash()).getBytes(StandardCharsets.UTF_8),
                fp.getBytes(StandardCharsets.UTF_8));
    }

    private CentralUser mapUser(ResultSet rs, int rowNum) throws SQLException {
        long reg = rs.getLong("register_number");
        Long registerNumber = rs.wasNull() ? null : reg;
        int yr = rs.getInt("year");
        Integer year = rs.wasNull() ? null : yr;
        Object enabledObj = rs.getObject("is_enabled");
        Object completeObj = rs.getObject("is_profile_complete");
        Timestamp until = rs.getTimestamp("disabled_until");
        return new CentralUser(
                rs.getString("id"),
                rs.getString("name"),
                registerNumber,
                rs.getString("email"),
                rs.getString("password"),
                rs.getString("role"),
                enabledObj instanceof Boolean b && b,
                until != null ? until.toLocalDateTime() : null,
                rs.getString("disable_reason"),
                completeObj instanceof Boolean c && c,
                rs.getBoolean("is_student"),
                rs.getBoolean("is_staff"),
                rs.getString("dept"),
                year,
                rs.getString("gender")
        );
    }
}
