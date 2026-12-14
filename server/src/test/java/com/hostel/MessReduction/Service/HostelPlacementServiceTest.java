package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.DTO.ReqDTO.ReductionFormReqDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Year and room for a request come from the hostel records, using the hostel app's room rule. */
class HostelPlacementServiceTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    private JdbcTemplate db;
    private HostelPlacementService service;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:placement;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=YEAR", "sa", "");
        db = new JdbcTemplate(ds);
        db.execute("CREATE TABLE students (user_id VARCHAR(64) PRIMARY KEY, dept VARCHAR(64), year INT)");
        db.execute("""
                CREATE TABLE student_room_records (id BIGINT PRIMARY KEY, student_id VARCHAR(64), status VARCHAR(16),
                  room_number VARCHAR(16), effective_from DATE, end_reason VARCHAR(32))""");
        service = new HostelPlacementService(new HostelDbReadService("", "", ""), ds);
    }

    @AfterEach
    void tearDown() {
        db.execute("DROP ALL OBJECTS");
    }

    private void room(long id, String student, String status, String room, LocalDate from, String endReason) {
        db.update("INSERT INTO student_room_records VALUES (?, ?, ?, ?, ?, ?)", id, student, status, room, from, endReason);
    }

    private ReductionFormReqDTO typed() {
        ReductionFormReqDTO dto = new ReductionFormReqDTO();
        dto.setYear(4);
        dto.setRoomNo("999");
        return dto;
    }

    @Test
    @DisplayName("Year and current room replace what the student sent")
    void appliesHostelRecords() {
        db.update("INSERT INTO students VALUES ('S1', 'CSE', 2)");
        room(1, "S1", "ROOM", "A-12", TODAY.minusMonths(3), "MOVED");
        room(2, "S1", "ROOM", "P-401", TODAY.minusDays(10), null);
        room(3, "S1", "ROOM", "B-7", TODAY.minusDays(5), "CORRECTED"); // voided by the office
        room(4, "S1", "ROOM", "C-1", TODAY.plusDays(3), null);           // not in force yet

        ReductionFormReqDTO dto = typed();
        service.applyTo(dto, "S1");

        assertEquals(2, dto.getYear());
        assertEquals("P-401", dto.getRoomNo());
        Map<String, Object> view = service.view("S1");
        assertEquals("CSE", view.get("department"));
        assertEquals(2, view.get("year"));
        assertEquals("P-401", view.get("roomNo"));
        assertNull(view.get("blockedReason"));
    }

    @Test
    @DisplayName("No room on record, or no room allotted yet, refuses the request")
    void refusesWithoutRoom() {
        db.update("INSERT INTO students VALUES ('S2', 'ECE', 1)");
        BadRequestException none = assertThrows(BadRequestException.class, () -> service.applyTo(typed(), "S2"));
        assertEquals(HostelPlacementService.NO_ROOM_MESSAGE, none.getMessage());

        room(1, "S2", "NOT_ALLOTTED", null, TODAY.minusDays(1), null);
        assertThrows(BadRequestException.class, () -> service.applyTo(typed(), "S2"));
        assertEquals(HostelPlacementService.NO_ROOM_MESSAGE, service.view("S2").get("blockedReason"));
    }

    @Test
    @DisplayName("No student record or no year refuses the request")
    void refusesWithoutYear() {
        BadRequestException missing = assertThrows(BadRequestException.class, () -> service.applyTo(typed(), "NOPE"));
        assertEquals(HostelPlacementService.NO_YEAR_MESSAGE, missing.getMessage());

        db.update("INSERT INTO students VALUES ('S3', 'MECH', NULL)");
        room(1, "S3", "ROOM", "101", TODAY.minusDays(1), null);
        assertThrows(BadRequestException.class, () -> service.applyTo(typed(), "S3"));
        assertEquals(HostelPlacementService.NO_YEAR_MESSAGE, service.view("S3").get("blockedReason"));
    }
}
