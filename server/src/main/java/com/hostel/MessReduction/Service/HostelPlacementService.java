package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.DTO.ReqDTO.ReductionFormReqDTO;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A student's department, year of study and current room, read from the GCES Hostel
 * records (students, student_room_records). These are kept in the hostel app, so a
 * mess reduction request takes them from there and never from what the student types.
 *
 * The current room follows the hostel app's own rule (RoomRecordService.roomsOn): the
 * latest record in force today, ignoring records the office voided as corrections.
 * Read-only; uses the dedicated hosteldb pool when one is configured.
 */
@Service
public class HostelPlacementService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    static final String NO_ROOM_MESSAGE =
            "Your room is not on record. Add your room number in the Room section of the GCES Hostel app, then apply.";
    static final String NO_YEAR_MESSAGE =
            "Your year of study is not on record in the GCES Hostel app. Please contact the hostel office.";

    /** [room] is null when no room is on record or the record says no room is allotted yet. */
    public record Placement(String department, Integer year, String room) {}

    private final JdbcTemplate jdbc;

    public HostelPlacementService(HostelDbReadService hostelDbReadService, DataSource dataSource) {
        JdbcTemplate dedicated = hostelDbReadService.getJdbcTemplate();
        this.jdbc = dedicated != null ? dedicated : new JdbcTemplate(dataSource);
    }

    public Optional<Placement> find(String centralUserId) {
        if (centralUserId == null || centralUserId.isBlank()) return Optional.empty();
        return jdbc.query("SELECT dept, year FROM students WHERE user_id = ?", (rs, i) -> {
            int y = rs.getInt("year");
            return new Placement(rs.getString("dept"), rs.wasNull() ? null : y, currentRoom(centralUserId));
        }, centralUserId).stream().findFirst();
    }

    private String currentRoom(String userId) {
        return jdbc.query("""
                SELECT status, room_number FROM student_room_records
                WHERE student_id = ? AND (end_reason IS NULL OR end_reason <> 'CORRECTED') AND effective_from <= ?
                ORDER BY effective_from DESC, id DESC
                LIMIT 1
                """, (rs, i) -> Optional.ofNullable("ROOM".equals(rs.getString("status")) ? rs.getString("room_number") : null),
                userId, LocalDate.now(ZONE)).stream().findFirst().flatMap(r -> r).orElse(null);
    }

    /** Sets the request's year and room from the hostel records, or refuses it if either is missing. */
    public void applyTo(ReductionFormReqDTO dto, String centralUserId) {
        Placement p = find(centralUserId).orElseThrow(() -> new BadRequestException(NO_YEAR_MESSAGE));
        if (p.year() == null || p.year() < 1 || p.year() > 4) throw new BadRequestException(NO_YEAR_MESSAGE);
        if (p.room() == null || p.room().isBlank()) throw new BadRequestException(NO_ROOM_MESSAGE);
        dto.setYear(p.year());
        dto.setRoomNo(p.room());
    }

    /** What the request form shows (read-only): department, year and room, with the reason a request cannot be made. */
    public Map<String, Object> view(String centralUserId) {
        Map<String, Object> out = new LinkedHashMap<>();
        Optional<Placement> p = find(centralUserId);
        out.put("department", p.map(Placement::department).orElse(null));
        out.put("year", p.map(Placement::year).orElse(null));
        out.put("roomNo", p.map(Placement::room).orElse(null));
        String blocked = null;
        if (p.isEmpty() || p.get().year() == null || p.get().year() < 1 || p.get().year() > 4) blocked = NO_YEAR_MESSAGE;
        else if (p.get().room() == null || p.get().room().isBlank()) blocked = NO_ROOM_MESSAGE;
        out.put("blockedReason", blocked);
        return out;
    }
}
