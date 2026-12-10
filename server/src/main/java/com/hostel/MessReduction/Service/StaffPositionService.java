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
 * Maps a person's central MessReduction responsibilities to MessReduction
 * positions.
 *
 * A position (a row of mr_staff_users, e.g. "deputyWarden3" = Boys Year 3
 * deputy warden) is a work queue: requests are routed to it and its history
 * stays with it. Positions are not accounts any more: nobody signs in with a
 * position's own password. People sign in with their GCESHostel staff ID and
 * act in the positions GCESOffice assigned to them; every action records the
 * person (see StaffUserDetails#getAuditName).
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
                    if (allYears && (position.getYear() == null || "warden".equals(position.getUserName()))) return true;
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
                Gender gender = Gender.valueOf(a.gender().toUpperCase(Locale.ROOT));
                StaffUsers row = staffUsersRepo.findByRoleAndGenderAndYear(Role.DeputyWarden, gender, a.year())
                        .orElseGet(() -> create("deputyWarden_" + gender.name().toLowerCase(Locale.ROOT) + "_" + a.year(),
                                Role.DeputyWarden, gender, a.year()));
                String hostel = gender == Gender.FEMALE ? "Girls" : "Boys";
                return Optional.of(new Position(row, "Deputy Warden - " + hostel + " hostel, Year " + a.year()));
            }
            case Warden -> {
                if (a.year() == null || a.year() == 0) {
                    StaffUsers row = staffUsersRepo.findByUserName("warden")
                            .filter(s -> s.getRole() == Role.Warden)
                            .or(() -> staffUsersRepo.findByRoleAndYearIsNullOrderByUserIdAsc(Role.Warden).stream().findFirst())
                            .orElseGet(() -> create("warden", Role.Warden, null, null));
                    return Optional.of(new Position(row, "Warden - All years"));
                }
                if (a.year() < 1 || a.year() > 4) return Optional.empty();
                // Year wardens are named warden<year>: notification routing relies on it.
                String name = "warden" + a.year();
                StaffUsers row = staffUsersRepo.findByUserName(name)
                        .filter(s -> s.getRole() == Role.Warden)
                        .orElseGet(() -> create(name, Role.Warden, null, a.year()));
                if (row.getYear() == null) {
                    row.setYear(a.year());
                    row = staffUsersRepo.save(row);
                }
                return Optional.of(new Position(row, "Warden - Year " + a.year()));
            }
            case Office -> {
                StaffUsers row = staffUsersRepo.findByRole(Role.Office).stream().findFirst()
                        .orElseGet(() -> create("office", Role.Office, null, null));
                return Optional.of(new Position(row, "Hostel Office"));
            }
            case ADMIN -> {
                StaffUsers row = staffUsersRepo.findByRole(Role.ADMIN).stream().findFirst()
                        .orElseGet(() -> create("MasterAdmin", Role.ADMIN, null, null));
                return Optional.of(new Position(row, "Mess Reduction Administrator"));
            }
            default -> {
                return Optional.empty();
            }
        }
    }

    /** Creates a position. Its password is random and never disclosed: positions cannot be signed in to directly. */
    private StaffUsers create(String username, Role role, Gender gender, Integer year) {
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
