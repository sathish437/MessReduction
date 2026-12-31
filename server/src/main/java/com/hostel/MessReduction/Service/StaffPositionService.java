package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.Repo.StaffUsersRepo;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Mess Reduction positions, and which one each person may work in.
 *
 * A position (a row of mr_staff_users) is a work queue identified by its role and
 * scope: a deputy warden queue per hostel and year, warden queues per year or for all
 * years, one hostel office queue and one administrator queue. Requests are routed to
 * it and its history stays with it. A position's user name is only a stored key:
 * nothing reads meaning from it, so no position name is fixed in code.
 *
 * Positions are not accounts: nobody signs in with a position's password. The hostel
 * office adds each person in GCES Office (their own staff ID and password) and gives
 * them Mess Reduction responsibilities there; people sign in with that staff ID and
 * act in the matching positions. Every action records the person
 * (see StaffUserDetails#getAuditName).
 */
@Service
@RequiredArgsConstructor
public class StaffPositionService {

    private static final Logger logger = LoggerFactory.getLogger(StaffPositionService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StaffUsersRepo staffUsersRepo;
    private final PasswordEncoder passwordEncoder;

    public record Position(StaffUsers staff, String label) {
        public String username() { return staff.getUserName(); }
        public Role role() { return staff.getRole(); }
    }

    /** Positions for the given responsibilities, in a stable order without duplicates. */
    @Transactional
    public List<Position> positionsFor(List<CentralIdentityService.Assignment> assignments) {
        Map<String, Position> result = new LinkedHashMap<>();
        for (CentralIdentityService.Assignment a : assignments) {
            try {
                resolve(a).ifPresent(p -> result.putIfAbsent(p.username(), p));
            } catch (RuntimeException e) {
                logger.error("Could not resolve MessReduction position for {}: {}", a, e.getMessage());
            }
        }
        return new ArrayList<>(result.values());
    }

    public static Optional<Role> toMrRole(String centralRole) {
        if (centralRole == null) return Optional.empty();
        return switch (centralRole.toUpperCase(Locale.ROOT)) {
            case "DEPUTY_WARDEN" -> Optional.of(Role.DeputyWarden);
            case "WARDEN" -> Optional.of(Role.Warden);
            case "OFFICE" -> Optional.of(Role.Office);
            case "ADMIN" -> Optional.of(Role.ADMIN);
            default -> Optional.empty();
        };
    }

    /**
     * Whether the responsibilities still cover the given position. Read-only (never creates
     * positions); used on every request to honour revocations made in GCES Office.
     */
    public static boolean holds(List<CentralIdentityService.Assignment> assignments, StaffUsers position) {
        // A warden position with no year covers all years.
        if (position == null || position.getRole() == null) return false;
        for (CentralIdentityService.Assignment a : assignments) {
            Optional<Role> role = toMrRole(a.role());
            if (role.isEmpty() || role.get() != position.getRole()) continue;
            switch (position.getRole()) {
                case DeputyWarden -> {
                    if (a.gender() != null && position.getGender() != null
                            && a.gender().equalsIgnoreCase(position.getGender().name())
                            && a.year() != null && a.year().equals(position.getYear())) {
                        return true;
                    }
                }
                case Warden -> {
                    boolean allYears = a.year() == null || a.year() == 0;
                    if (allYears && position.getYear() == null) return true;
                    if (!allYears && a.year().equals(position.getYear())) return true;
                }
                case Office, ADMIN -> {
                    return true;
                }
            }
        }
        return false;
    }

    private Optional<Position> resolve(CentralIdentityService.Assignment a) {
        Optional<Role> roleOpt = toMrRole(a.role());
        if (roleOpt.isEmpty()) return Optional.empty();
        Role role = roleOpt.get();

        switch (role) {
            case DeputyWarden -> {
                if (a.gender() == null || a.year() == null || a.year() < 1 || a.year() > 4) return Optional.empty();
                StaffUsers row = deputyQueue(Gender.valueOf(a.gender().toUpperCase(Locale.ROOT)), a.year());
                return Optional.of(new Position(row, label(row)));
            }
            case Warden -> {
                Integer year = (a.year() == null || a.year() == 0) ? null : a.year();
                if (year != null && (year < 1 || year > 4)) return Optional.empty();
                StaffUsers row = wardenQueue(year);
                return Optional.of(new Position(row, label(row)));
            }
            case Office, ADMIN -> {
                StaffUsers row = singleQueue(role);
                return Optional.of(new Position(row, label(row)));
            }
            default -> {
                return Optional.empty();
            }
        }
    }

    /** What a position is, in words: "Deputy Warden for Final Year Boys". */
    public static String label(StaffUsers p) {
        if (p == null || p.getRole() == null) return "";
        return switch (p.getRole()) {
            case DeputyWarden -> "Deputy Warden for " + (p.getYear() == null ? "" : yearName(p.getYear()) + " ") + (p.getGender() == Gender.FEMALE ? "Girls" : "Boys");
            case Warden -> "Warden for " + (p.getYear() == null ? "All Years" : yearName(p.getYear()));
            case Office -> "Hostel Office";
            case ADMIN -> "Mess Reduction Administrator";
        };
    }

    private static String yearName(int year) {
        return switch (year) {
            case 1 -> "1st Year";
            case 2 -> "2nd Year";
            case 3 -> "3rd Year";
            default -> "Final Year";
        };
    }

    /** The role of the position with this user name, if it is a position (students are not). */
    @Transactional(readOnly = true)
    public Optional<Role> roleOf(String positionUserName) {
        if (positionUserName == null || positionUserName.isBlank()) return Optional.empty();
        return staffUsersRepo.findByUserName(positionUserName).map(StaffUsers::getRole);
    }

    /**
     * The deputy warden queue for one hostel and year. Created the first time a request or an
     * assignment needs it, so a request made before the office assigns anyone waits in its queue.
     */
    @Transactional
    public synchronized StaffUsers deputyQueue(Gender gender, int year) {
        return staffUsersRepo.findByRoleAndGenderAndYearOrderByUserIdAsc(Role.DeputyWarden, gender, year).stream().findFirst()
                .orElseGet(() -> create("deputy_warden_" + gender.name().toLowerCase(Locale.ROOT) + "_year_" + year,
                        Role.DeputyWarden, gender, year));
    }

    /** The warden queue for one year, or for all years when [year] is null. */
    @Transactional
    public synchronized StaffUsers wardenQueue(Integer year) {
        List<StaffUsers> rows = year == null
                ? staffUsersRepo.findByRoleAndYearIsNullOrderByUserIdAsc(Role.Warden)
                : staffUsersRepo.findByRoleAndYearOrderByUserIdAsc(Role.Warden, year);
        if (!rows.isEmpty()) return rows.get(0);
        return create(year == null ? "warden_all_years" : "warden_year_" + year, Role.Warden, null, year);
    }

    /** Warden queues that cover a year: that year's and the all-years one. */
    @Transactional(readOnly = true)
    public List<StaffUsers> wardensCovering(Integer year) {
        return staffUsersRepo.findByRole(Role.Warden).stream()
                .filter(w -> w.getYear() == null || w.getYear().equals(year))
                .toList();
    }

    /** The hostel office queue or the administrator queue (one each). */
    @Transactional
    public synchronized StaffUsers singleQueue(Role role) {
        return staffUsersRepo.findByRole(role).stream()
                .min(java.util.Comparator.comparing(StaffUsers::getUserId))
                .orElseGet(() -> create(role == Role.Office ? "hostel_office" : "mess_reduction_admin", role, null, null));
    }

    /** Creates a position. Its password is random and never disclosed: positions cannot be signed in to directly. */
    private StaffUsers create(String key, Role role, Gender gender, Integer year) {
        // The key only has to be unique; an older row may already use it for something else.
        String username = key;
        for (int n = 2; staffUsersRepo.existsByUserName(username); n++) username = key + "_" + n;
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        StaffUsers staff = new StaffUsers();
        staff.setUserName(username);
        staff.setRole(role);
        staff.setGender(gender);
        staff.setYear(year);
        staff.setGmail(username.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "") + "@positions.messreduction.local");
        staff.setPassword(passwordEncoder.encode(Base64.getEncoder().encodeToString(bytes)));
        StaffUsers saved = staffUsersRepo.save(staff);
        logger.info("Created MessReduction position {} ({})", username, role);
        return saved;
    }
}
