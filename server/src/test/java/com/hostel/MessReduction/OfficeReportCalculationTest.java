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

    // The report shows the days the bill reduces (ReducedDays): the leaving and arrival days
    // are billed, and the deduction N is taken from the days in between. These forms were
    // stored the old way ((leave to arrival, both included) - N), so N is worked out from
    // the stored days and they are recounted; the deduction setting now does not matter.

    @Test
    @DisplayName("Office Report: Arjun Kumar (15-Nov to 18-Nov, stored 1 with N=3) -> 2 days in between, nothing reduced")
    void testArjunKumar_N3() {
        ReductionForm form = createForm("Arjun Kumar", LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 18), 1L);
        ReductionFormResDTO dto = ReductionFormMapper.mapToOfficeReportDTO(form, 3);

        assertNotNull(dto);
        assertEquals(0L, dto.getTotalHolidays());
        assertEquals("", dto.getMonthWiseHolidays());
    }

    @Test
    @DisplayName("Office Report: Deepika Singh (16-Nov to 19-Nov, stored 1) and Deepak (17-Nov to 20-Nov) -> nothing reduced")
    void testDeepikaSingh_N3() {
        for (int day : new int[]{16, 17}) {
            ReductionForm form = createForm("Student " + day, LocalDate.of(2026, 11, day), LocalDate.of(2026, 11, day + 3), 1L);
            ReductionFormResDTO dto = ReductionFormMapper.mapToOfficeReportDTO(form, 3);
            assertEquals(0L, dto.getTotalHolidays());
        }
    }

    @Test
    @DisplayName("Office Report: Sathish (13-Nov to 13-Dec, stored 28 with N=3) -> 29 days in between, 26 reduced (Nov: 17, Dec: 9)")
    void testSathish_N3() {
        ReductionForm form = createForm("Sathish", LocalDate.of(2026, 11, 13), LocalDate.of(2026, 12, 13), 28L);
        ReductionFormResDTO dto = ReductionFormMapper.mapToOfficeReportDTO(form, 3);

        assertNotNull(dto);
        assertEquals(26L, dto.getTotalHolidays());
        assertEquals("Nov: 17, Dec: 9", dto.getMonthWiseHolidays());
    }

    @Test
    @DisplayName("Setting changed to N=2 later: the deduction the form was counted with still applies (Sathish 26)")
    void testDynamicSetting_N2() {
        ReductionForm sathish = createForm("Sathish", LocalDate.of(2026, 11, 13), LocalDate.of(2026, 12, 13), 28L);
        assertEquals(26L, ReductionFormMapper.mapToOfficeReportDTO(sathish, 2).getTotalHolidays());

        ReductionForm counted = createForm("New Request", LocalDate.of(2027, 4, 28), LocalDate.of(2027, 5, 6), 4L);
        counted.setHolidayDeductionDays(3);
        ReductionFormResDTO dto = ReductionFormMapper.mapToOfficeReportDTO(counted, 2);
        assertEquals(4L, dto.getTotalHolidays());
        assertEquals("Apr: 2, May: 2", dto.getMonthWiseHolidays());
        // The student and staff views show the same count.
        assertEquals(4L, ReductionFormMapper.mapToReductionFormResDTO(counted).getTotalHolidays());
    }

    @Test
    @DisplayName("Form without a stored count (older data): counted with the current N (N=0: Arjun 2, Sathish 29)")
    void testDynamicSetting_N0() {
        ReductionForm arjun = createForm("Arjun Kumar", LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 18), null);
        ReductionFormResDTO arjunDto = ReductionFormMapper.mapToOfficeReportDTO(arjun, 0);
        assertEquals(2L, arjunDto.getTotalHolidays());
        assertEquals("Nov: 2", arjunDto.getMonthWiseHolidays());

        ReductionForm sathish = createForm("Sathish", LocalDate.of(2026, 11, 13), LocalDate.of(2026, 12, 13), null);
        ReductionFormResDTO sathishDto = ReductionFormMapper.mapToOfficeReportDTO(sathish, 0);
        assertEquals(29L, sathishDto.getTotalHolidays());
        assertEquals("Nov: 17, Dec: 12", sathishDto.getMonthWiseHolidays());
    }
}
