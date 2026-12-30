package com.hostel.MessReduction.utils;

import com.hostel.MessReduction.DTO.ResDTO.DecisionDTO;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.Entity.FormStatus;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.Entity.ReductionFormHistory;
import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.Repo.StaffUsersRepo;
import com.hostel.MessReduction.Service.StaffPositionService;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Turns the stored actor, "position (Person Name, STAFFID)", into what people read:
 * "Person Name, 4th year Deputy Warden, Boys hostel". The role comes from the position's
 * row, never from its key. Make one per request: it remembers the positions it looked up.
 */
public final class ActorNames {

    private static final String AUTO_BY = "Auto Accept set by ";

    private final StaffUsersRepo positions;
    private final Map<String, Optional<StaffUsers>> seen = new HashMap<>();

    public ActorNames(StaffUsersRepo positions) {
        this.positions = positions;
    }

    /** The role of a position in words, or null when there is no such position. */
    public String positionLabel(String key) {
        if (key == null || key.isBlank() || positions == null) return null;
        return seen.computeIfAbsent(key.trim(), k -> Objects.requireNonNullElse(positions.findByUserName(k), Optional.empty()))
                .map(StaffPositionService::label).filter(s -> !s.isBlank()).orElse(null);
    }

    /** Person and role. A value that is not a staff actor ("student", "system") is returned as it is. */
    public String text(String actor) {
        if (actor == null || actor.isBlank()) return null;
        String value = actor.trim();
        int open = value.indexOf(" (");
        if (open < 0) return Objects.requireNonNullElse(positionLabel(value), value);
        // Long values are cut when stored, so the closing bracket can be missing.
        String inside = value.substring(open + 2);
        if (inside.endsWith(")")) inside = inside.substring(0, inside.length() - 1);
        if (isAutomatic(value)) return inside.startsWith(AUTO_BY) ? text(inside.substring(AUTO_BY.length())) : null;
        int comma = inside.lastIndexOf(',');
        String person = (comma < 0 ? inside : inside.substring(0, comma)).trim();
        String role = positionLabel(value.substring(0, open));
        return role == null ? person : person + ", " + role;
    }

    public static boolean isAutomatic(String actor) {
        return actor != null && actor.startsWith("SYSTEM");
    }

    /** Which stage a history event decided, or null when it is not a decision. */
    public static Role stageOf(ReductionFormHistory h) {
        FormStatus from = h.getFromStatus(), to = h.getToStatus();
        if (to == null || from == to) return null;
        return switch (to) {
            case RejectedDeputyWarden -> Role.DeputyWarden;
            case RejectedWarden -> Role.Warden;
            case RejectedOffice, Approved -> Role.Office;
            case PendingWarden -> from == FormStatus.PendingDeputyWarden ? Role.DeputyWarden : null;
            case PendingOffice -> from == FormStatus.PendingWarden ? Role.Warden : null;
            default -> null;
        };
    }

    public static boolean isRejection(ReductionFormHistory h) {
        return h.getToStatus() != null && h.getToStatus().name().startsWith("Rejected");
    }

    /** Who decided: the person with their role, or the stage's role when no person was recorded. */
    public String decidedBy(ReductionFormHistory h, ReductionForm form) {
        String by = text(h.getPerformedBy());
        if (by != null) return by;
        Role stage = stageOf(h);
        if (stage == Role.DeputyWarden) {
            return Objects.requireNonNullElse(positionLabel(form.getAssignedDeputyWarden()), "Deputy Warden");
        }
        return stage == Role.Warden ? "Warden" : "Hostel Office";
    }

    /** Every approval and rejection of a request, oldest first. */
    public List<DecisionDTO> decisions(ReductionForm form, boolean forStaff) {
        if (form.getHistory() == null) return List.of();
        return form.getHistory().stream()
                .filter(h -> stageOf(h) != null)
                .sorted(Comparator.comparing(ReductionFormHistory::getEventTimestamp, Comparator.nullsFirst(Comparator.naturalOrder())))
                .map(h -> new DecisionDTO(stageOf(h), isRejection(h) ? "Rejected" : "Approved", decidedBy(h, form),
                        h.getEventTimestamp(), forStaff && isAutomatic(h.getPerformedBy()) ? true : null,
                        isRejection(h) ? h.getComment() : null))
                .toList();
    }

    /** Adds the names of the people who acted to a request that is about to be sent. */
    public ReductionFormResDTO addTo(ReductionFormResDTO dto, ReductionForm form, boolean forStaff) {
        dto.setDecisions(decisions(form, forStaff));
        dto.setAssignedDeputyWardenLabel(positionLabel(form.getAssignedDeputyWarden()));
        dto.setVerifiedBy(text(form.getVerifiedBy()));
        return dto;
    }
}
