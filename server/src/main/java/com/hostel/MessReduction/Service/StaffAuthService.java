package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.InvalidCredentialsException;
import com.hostel.MessReduction.CustomException.PositionChoiceRequiredException;
import com.hostel.MessReduction.DTO.ReqDTO.StaffUsersReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.StaffLoginResDTO;
import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.security.StaffJwtUtil;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Staff sign-in with the central GCESHostel identity.
 *
 * Staff sign in with their own GCESHostel staff ID (or email) and password.
 * What they may do here comes only from their active MESS_REDUCTION
 * responsibilities in staff_app_roles, managed from GCESOffice. There are no
 * MessReduction-only staff accounts or shared position passwords.
 */
@Service
@RequiredArgsConstructor
public class StaffAuthService {
    private static final Logger logger = LoggerFactory.getLogger(StaffAuthService.class);
    private static final String INVALID = "Invalid staff ID or password.";
    /** Central password hashes are BCrypt (GCESHostel BCryptPasswordEncoder). */
    private static final BCryptPasswordEncoder CENTRAL_ENCODER = new BCryptPasswordEncoder();

    private final CentralIdentityService centralIdentityService;
    private final StaffPositionService staffPositionService;
    private final StaffJwtUtil staffJwtUtil;

    public StaffLoginResDTO login(StaffUsersReqDTO req) {
        if (req == null || req.getUserName() == null || req.getPassword() == null) {
            throw new InvalidCredentialsException(INVALID);
        }
        String identifier = req.getUserName().trim();
        CentralIdentityService.CentralUser user = centralIdentityService.findStaffByIdentifier(identifier)
                .orElse(null);
        if (user == null || user.passwordHash() == null
                || !CENTRAL_ENCODER.matches(req.getPassword(), user.passwordHash())) {
            logger.warn("Invalid staff login attempt for identifier: {}", identifier);
            throw new InvalidCredentialsException(INVALID);
        }
        return issueSession(user, req.getRole(), req.getPosition());
    }

    /**
     * Issues a session for an already-authenticated central staff member (password login or
     * GCESHostel SSO). Picks the position matching the requested role/position; when several
     * match, asks the client to choose (409 CHOOSE_POSITION).
     */
    public StaffLoginResDTO issueSession(CentralIdentityService.CentralUser user, Role requestedRole, String requestedPosition) {
        String block = CentralIdentityService.accountBlockReason(user);
        if (block != null) {
            throw new AccessDeniedException(block);
        }
        if (!user.staff()) {
            throw new AccessDeniedException("Only hostel staff can sign in to the Mess Reduction staff portal.");
        }

        List<StaffPositionService.Position> all = staffPositionService.positionsFor(
                centralIdentityService.activeAssignments(user.id()));
        if (all.isEmpty()) {
            logger.info("Staff {} has no Mess Reduction responsibilities", user.id());
            throw new AccessDeniedException(
                    "You have no Mess Reduction responsibilities. Ask the Hostel Office to assign them in GCES Office.");
        }

        List<StaffPositionService.Position> candidates = all.stream()
                .filter(p -> requestedRole == null || p.role() == requestedRole)
                .filter(p -> requestedPosition == null || requestedPosition.isBlank()
                        || p.username().equals(requestedPosition.trim()))
                .toList();
        if (candidates.isEmpty()) {
            throw new PositionChoiceRequiredException(
                    requestedRole != null
                            ? "You are not assigned as " + requestedRole.name() + " in Mess Reduction. Choose one of your positions."
                            : "Choose one of your Mess Reduction positions.",
                    describe(all));
        }
        if (candidates.size() > 1) {
            throw new PositionChoiceRequiredException(
                    "You hold several Mess Reduction positions. Choose the one to work in.", describe(candidates));
        }

        StaffPositionService.Position position = candidates.get(0);
        String token = staffJwtUtil.generateToken(
                position.username(), position.role(), user.id(), user.name(),
                CentralIdentityService.fingerprint(user.passwordHash()));
        logger.info("Staff {} signed in to Mess Reduction as {}", user.id(), position.username());
        StaffUsers row = position.staff();
        return new StaffLoginResDTO(token, position.username(), position.role(),
                user.id(), user.name(), position.label(), describe(all),
                row.getGender() == null ? null : row.getGender().name(), row.getYear());
    }

    /** The signed-in person and every role they hold now, as assigned in GCES Office. */
    public Map<String, Object> profile(com.hostel.MessReduction.security.StaffUserDetails staff) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("staffId", staff.getActorId());
        m.put("name", staff.getActorName());
        m.put("position", staff.getUsername());
        m.put("positionLabel", StaffPositionService.label(staff.getStaffUsers()));
        m.put("roles", describe(staffPositionService.positionsFor(centralIdentityService.activeAssignments(staff.getActorId()))));
        return m;
    }

    public static List<Map<String, String>> describe(List<StaffPositionService.Position> positions) {
        return positions.stream().map(p -> {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("position", p.username());
            m.put("role", p.role().name());
            m.put("label", p.label());
            if (p.staff().getGender() != null) m.put("gender", p.staff().getGender().name());
            if (p.staff().getYear() != null) m.put("year", String.valueOf(p.staff().getYear()));
            return m;
        }).toList();
    }
}
