package com.hostel.MessReduction;

import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.Entity.FormStatus;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.MappingDTO.ReductionFormMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class OfficeReportCalculationTest {

    private ReductionForm createForm(String studentName, LocalDate leave, LocalDate arrival, Long dbStoredHolidays) {
        StudentDetails student = new StudentDetails();
        student.setName(studentName);
        student.setDepartment("CSE");
        student.setRegisterNo("REG_" + studentName.replace(" ", ""));

        ReductionForm form = new ReductionForm();
        form.setFormId(999L);
        form.setStudentDetails(student);
        form.setLeaveDate(leave);
        form.setArrivalDate(arrival);
        form.setTotalHolidays(dbStoredHolidays);
        form.setCurrentStatus(FormStatus.Approved);
        return form;
    }

    // The approved number of days is the one stored on the form when it was submitted
    // (inclusive days away minus N at that time). The report shows it unchanged, whatever
    // the deduction setting is now, so a setting change never alters approved reductions.

    @Test
    @DisplayName("Office Report: Arjun Kumar (15-Nov to 18-Nov, approved 1 with N=3) -> 1 holiday (Nov: 1)")
    void testArjunKumar_N3() {
        ReductionForm form = createForm("Arjun Kumar", LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 18), 1L);
        ReductionFormResDTO dto = ReductionFormMapper.mapToOfficeReportDTO(form, 3);

        assertNotNull(dto);
        assertEquals(1L, dto.getTotalHolidays());
        assertEquals("Nov: 1", dto.getMonthWiseHolidays());
    }

    @Test
    @DisplayName("Office Report: Deepika Singh (16-Nov to 19-Nov, approved 1) -> 1 holiday (Nov: 1)")
    void testDeepikaSingh_N3() {
        ReductionForm form = createForm("Deepika Singh", LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 19), 1L);
        ReductionFormResDTO dto = ReductionFormMapper.mapToOfficeReportDTO(form, 3);

        assertNotNull(dto);
        assertEquals(1L, dto.getTotalHolidays());
        assertEquals("Nov: 1", dto.getMonthWiseHolidays());
    }

    @Test
    @DisplayName("Office Report: Deepak Subramanian (17-Nov to 20-Nov, approved 1) -> 1 holiday (Nov: 1)")
    void testDeepakSubramanian_N3() {
        ReductionForm form = createForm("Deepak Subramanian", LocalDate.of(2026, 11, 17), LocalDate.of(2026, 11, 20), 1L);
        ReductionFormResDTO dto = ReductionFormMapper.mapToOfficeReportDTO(form, 3);

        assertNotNull(dto);
        assertEquals(1L, dto.getTotalHolidays());
        assertEquals("Nov: 1", dto.getMonthWiseHolidays());
    }

    @Test
    @DisplayName("Office Report: Sathish (13-Nov to 13-Dec, approved 28) -> 28 holidays (Nov: 15, Dec: 13)")
    void testSathish_N3() {
        ReductionForm form = createForm("Sathish", LocalDate.of(2026, 11, 13), LocalDate.of(2026, 12, 13), 28L);
        ReductionFormResDTO dto = ReductionFormMapper.mapToOfficeReportDTO(form, 3);

        assertNotNull(dto);
        assertEquals(28L, dto.getTotalHolidays());
        assertEquals("Nov: 15, Dec: 13", dto.getMonthWiseHolidays());
    }

    @Test
    @DisplayName("Setting changed to N=2 after approval: approved days stay as stored (Arjun 1, Sathish 28)")
    void testDynamicSetting_N2() {
        ReductionForm arjun = createForm("Arjun Kumar", LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 18), 1L);
        ReductionFormResDTO arjunDto = ReductionFormMapper.mapToOfficeReportDTO(arjun, 2);
        assertEquals(1L, arjunDto.getTotalHolidays());
        assertEquals("Nov: 1", arjunDto.getMonthWiseHolidays());

        ReductionForm sathish = createForm("Sathish", LocalDate.of(2026, 11, 13), LocalDate.of(2026, 12, 13), 28L);
        ReductionFormResDTO sathishDto = ReductionFormMapper.mapToOfficeReportDTO(sathish, 2);
        assertEquals(28L, sathishDto.getTotalHolidays());
        assertEquals("Nov: 15, Dec: 13", sathishDto.getMonthWiseHolidays());
    }

    @Test
    @DisplayName("Form without a stored count (older data): computed with the current N (N=0: Arjun 4, Sathish 31)")
    void testDynamicSetting_N0() {
        ReductionForm arjun = createForm("Arjun Kumar", LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 18), null);
        ReductionFormResDTO arjunDto = ReductionFormMapper.mapToOfficeReportDTO(arjun, 0);
        assertEquals(4L, arjunDto.getTotalHolidays());
        assertEquals("Nov: 4", arjunDto.getMonthWiseHolidays());

        ReductionForm sathish = createForm("Sathish", LocalDate.of(2026, 11, 13), LocalDate.of(2026, 12, 13), null);
        ReductionFormResDTO sathishDto = ReductionFormMapper.mapToOfficeReportDTO(sathish, 0);
        assertEquals(31L, sathishDto.getTotalHolidays());
        assertEquals("Nov: 18, Dec: 13", sathishDto.getMonthWiseHolidays());
    }
}
