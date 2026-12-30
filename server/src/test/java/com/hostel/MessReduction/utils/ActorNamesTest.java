package com.hostel.MessReduction.utils;

import com.hostel.MessReduction.Entity.*;
import com.hostel.MessReduction.Repo.StaffUsersRepo;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ActorNamesTest {

    private final StaffUsersRepo repo = mock(StaffUsersRepo.class);
    private ActorNames names;

    @BeforeEach
    void setUp() {
        when(repo.findByUserName(any())).thenReturn(Optional.empty());
        // Keys that say nothing true about the position: the role must come from the row.
        position("queue_a", Role.DeputyWarden, Gender.MALE, 4);
        position("queue_b", Role.Warden, null, null);
        position("queue_c", Role.Office, null, null);
        names = new ActorNames(repo);
    }

    private void position(String key, Role role, Gender gender, Integer year) {
        StaffUsers s = new StaffUsers();
        s.setUserName(key);
        s.setRole(role);
        s.setGender(gender);
        s.setYear(year);
        when(repo.findByUserName(key)).thenReturn(Optional.of(s));
    }

    private static ReductionFormHistory event(FormStatus from, FormStatus to, String by, String comment, int minute) {
        ReductionFormHistory h = new ReductionFormHistory();
        h.setFromStatus(from);
        h.setToStatus(to);
        h.setPerformedBy(by);
        h.setComment(comment);
        h.setEventTimestamp(LocalDateTime.of(2026, 12, 1, 10, minute));
        return h;
    }

    @Test
    @DisplayName("The person is shown with the role of the position, without the staff ID or the key")
    void personWithRole() {
        assertEquals("A. Kumar, 4th year Deputy Warden, Boys hostel", names.text("queue_a (A. Kumar, STF012)"));
        assertEquals("Dr. S. Devi, M.E., Warden, all years", names.text("queue_b (Dr. S. Devi, M.E., STF013)"));
        assertEquals("STF014, Hostel Office", names.text("queue_c (STF014)"));
        assertEquals("A. Kumar, 4th year Deputy Warden, Boys hostel",
                names.text("SYSTEM (Auto Accept set by queue_a (A. Kumar, STF012))"));
        // Cut at 255 characters when stored.
        assertEquals("A. Kumar, 4th year Deputy Warden, Boys hostel",
                names.text("SYSTEM (Auto Accept set by queue_a (A. Kumar, STF"));
        assertEquals("A. Kumar", names.text("removed_position (A. Kumar, STF012)"));
        assertEquals("4th year Deputy Warden, Boys hostel", names.text("queue_a"));
        assertEquals("student", names.text("student"));
        assertNull(names.text(null));
        assertNull(names.text("SYSTEM (Auto Accept)"));
    }

    @Test
    @DisplayName("Decisions list every approval and rejection, also after a resubmission")
    void decisions() {
        ReductionForm f = new ReductionForm();
        f.setAssignedDeputyWarden("queue_a");
        f.setHistory(List.of(
                event(null, FormStatus.PendingDeputyWarden, "student", null, 0),
                event(FormStatus.PendingDeputyWarden, FormStatus.RejectedDeputyWarden, "queue_a (A. Kumar, STF012)", "Wrong dates", 1),
                event(FormStatus.RejectedDeputyWarden, FormStatus.PendingDeputyWarden, "student", null, 2),
                event(FormStatus.PendingDeputyWarden, FormStatus.PendingWarden, "SYSTEM (Auto Accept)", null, 3),
                event(FormStatus.PendingWarden, FormStatus.PendingOffice, "SYSTEM (Auto Accept set by queue_b (B. Rani, STF013))", null, 4),
                event(FormStatus.PendingOffice, FormStatus.PendingOffice, "queue_c (C. Das, STF014)", "verified", 5),
                event(FormStatus.PendingOffice, FormStatus.Approved, "queue_c (C. Das, STF014)", null, 6)));

        var list = names.decisions(f, true);
        assertEquals(List.of("Rejected", "Approved", "Approved", "Approved"), list.stream().map(d -> d.action()).toList());
        assertEquals("Wrong dates", list.get(0).reason());
        assertEquals("4th year Deputy Warden, Boys hostel", list.get(1).by()); // nobody recorded: the position
        assertEquals("B. Rani, Warden, all years", list.get(2).by());
        assertEquals(Boolean.TRUE, list.get(2).auto());
        assertNull(list.get(3).auto());
        assertTrue(names.decisions(f, false).stream().allMatch(d -> d.auto() == null));
        // One lookup per position, however many events name it.
        verify(repo, times(1)).findByUserName("queue_b");
    }

    @Test
    @DisplayName("The Excel report names who approved each stage")
    void excel() throws Exception {
        ReductionForm f = new ReductionForm();
        f.setAssignedDeputyWarden("queue_a");
        f.setHistory(List.of(
                event(FormStatus.PendingDeputyWarden, FormStatus.PendingWarden, "queue_a (A. Kumar, STF012)", null, 1),
                event(FormStatus.PendingWarden, FormStatus.PendingOffice, "SYSTEM (Auto Accept set by queue_b (B. Rani, STF013))", null, 2),
                event(FormStatus.PendingOffice, FormStatus.Approved, "queue_c (C. Das, STF014)", null, 3)));
        var dto = names.addTo(new ReductionFormResDTO(), f, true);
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(ExcelReportHelper.generateExcelReport(List.of(dto))))) {
            var row = book.getSheetAt(0).getRow(1);
            assertEquals("A. Kumar, 4th year Deputy Warden, Boys hostel", row.getCell(9).getStringCellValue());
            assertEquals("B. Rani, Warden, all years (auto-approval)", row.getCell(10).getStringCellValue());
            assertEquals("C. Das, Hostel Office", row.getCell(11).getStringCellValue());
        }
    }
}
