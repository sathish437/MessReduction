package com.hostel.MessReduction.Flow;

import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.DTO.ReqDTO.ApprovalDateEdit;
import com.hostel.MessReduction.Entity.ReductionForm;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ApprovalDateEditTest {
    private final LocalDate start = LocalDate.of(2026, 12, 28);
    private final ReductionForm form = new ReductionForm();

    ApprovalDateEditTest() {
        form.setLeaveDate(start);
        form.setArrivalDate(start.plusDays(9));
        form.setLeaveTime(LocalTime.NOON);
        form.setArrivalTime(LocalTime.NOON);
    }

    private ApprovalDateEdit edit(int days, String reason) {
        return new ApprovalDateEdit(start, LocalTime.NOON, start.plusDays(9), LocalTime.NOON,
                start, LocalTime.NOON, start.plusDays(days), LocalTime.NOON, reason);
    }

    @Test void exactBoundaryAcrossMonths() {
        var error = assertThrows(BadRequestException.class, () -> edit(4, "Correction").validate(form, start, 3));
        assertTrue(error.getMessage().contains("2027-01-02"));
        assertEquals(1, edit(5, "Correction").validate(form, start, 3));
        assertEquals(2, edit(5, "Correction").validate(form, start, 2));
    }

    @Test void rejectsUnchangedPastReversedAndStaleSchedules() {
        for (int days : new int[]{-1, 0, 1, 3, 9})
            assertThrows(BadRequestException.class, () -> edit(days, "Correction").validate(form, start, 3));
        assertThrows(BadRequestException.class, () -> edit(6, " ").validate(form, start, 3));
        assertThrows(BadRequestException.class, () -> edit(6, "Correction").validate(form, start.plusDays(1), 3));
        form.setArrivalTime(LocalTime.MIDNIGHT);
        assertThrows(BadRequestException.class, () -> edit(6, "Correction").validate(form, start, 3));
    }
}
