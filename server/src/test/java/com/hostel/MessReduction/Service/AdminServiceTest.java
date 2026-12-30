package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.StudentNotFoundException;
import com.hostel.MessReduction.DTO.ResDTO.PaginatedResponseDTO;
import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.DTO.ResDTO.StudentResponseDTO;
import com.hostel.MessReduction.Entity.FormStatus;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.Repo.ReductionFormRepo;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
import com.hostel.MessReduction.Repo.SystemSettingsRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private StudentDetailsRepo studentDetailsRepo;
    @Mock
    private ReductionFormRepo reductionFormRepo;
    @Mock
    private SystemSettingsRepo systemSettingsRepo;

    @Mock
    private com.hostel.MessReduction.Repo.StaffUsersRepo staffUsersRepo;

    @InjectMocks
    private AdminService adminService;

    private StudentDetails alice;
    private StudentDetails bala;

    @BeforeEach
    void setUp() {
        alice = student(1L, "Alice", "730421104001");
        bala = student(2L, "Bala", "730421104002");
        // No HOLIDAY_DEDUCTION_DAYS row: the default of 3 applies.
        lenient().when(systemSettingsRepo.findById("HOLIDAY_DEDUCTION_DAYS")).thenReturn(Optional.empty());
    }

    private static StudentDetails student(Long id, String name, String regNo) {
        StudentDetails s = new StudentDetails();
        s.setStudentId(id);
        s.setName(name);
        s.setRegisterNo(regNo);
        s.setRollNo(regNo);
        s.setDepartment("CSE");
        s.setCurrentYear(2);
        return s;
    }

    /** Leave 28 Apr, arrive 6 May, deduction 3: 29 Apr to 5 May is 7 days, 4 reduced (Apr 2, May 2). */
    private static ReductionForm form(Long id, StudentDetails s, FormStatus status, LocalDate leave, LocalDate arrive, boolean deleted) {
        ReductionForm f = new ReductionForm();
        f.setFormId(id);
        f.setStudentDetails(s);
        f.setCurrentStatus(status);
        f.setLeaveDate(leave);
        f.setArrivalDate(arrive);
        f.setHolidayDeductionDays(3);
        f.setDeletedByStudent(deleted);
        return f;
    }

    @Test
    @DisplayName("Each student shows the number of approved reductions and the reduced days, counting only approved, not deleted requests")
    @SuppressWarnings("unchecked")
    void listCountsOnlyApprovedNotDeleted() {
        when(studentDetailsRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(alice, bala), PageRequest.of(0, 10), 2));
        when(reductionFormRepo.findByStudentDetailsStudentIdIn(any())).thenReturn(List.of(
                form(10L, alice, FormStatus.Approved, LocalDate.of(2026, 4, 28), LocalDate.of(2026, 5, 6), false), // 4 days
                form(11L, alice, FormStatus.Approved, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 10), false),  // 8 in between - 3 = 5
                form(12L, alice, FormStatus.RejectedWarden, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 20), false),
                form(13L, alice, FormStatus.Approved, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 20), true),
                form(14L, bala, FormStatus.PendingOffice, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 20), false)
        ));

        PaginatedResponseDTO<StudentResponseDTO> page = adminService.getStudents(null, null, null, null, 0, 10, "studentId", "desc");

        StudentResponseDTO a = page.getContent().get(0);
        assertEquals(2, a.getApprovedReductions());
        assertEquals(9, a.getReducedDays());
        StudentResponseDTO b = page.getContent().get(1);
        assertEquals(0, b.getApprovedReductions());
        assertEquals(0, b.getReducedDays());
    }

    @Test
    @DisplayName("An unknown sort column falls back to the student id instead of failing; 'year' sorts by current year")
    @SuppressWarnings("unchecked")
    void sortIsWhitelisted() {
        when(studentDetailsRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10), 0));
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);

        adminService.getStudents(null, null, null, null, 0, 10, "password; drop", "asc");
        adminService.getStudents(null, null, null, null, 0, 10, "year", "asc");

        verify(studentDetailsRepo, times(2)).findAll(any(Specification.class), pageable.capture());
        assertNotNull(pageable.getAllValues().get(0).getSort().getOrderFor("studentId"));
        assertNotNull(pageable.getAllValues().get(1).getSort().getOrderFor("currentYear"));
        verify(reductionFormRepo, never()).findByStudentDetailsStudentIdIn(any());
    }

    @Test
    @DisplayName("The details list every request with its status, reduced days and month-wise split, newest first")
    void studentReductionsListAllWithMonthSplit() {
        when(studentDetailsRepo.findById(1L)).thenReturn(Optional.of(alice));
        when(reductionFormRepo.findByStudentDetailsStudentId(1L)).thenReturn(List.of(
                form(10L, alice, FormStatus.Approved, LocalDate.of(2026, 4, 28), LocalDate.of(2026, 5, 6), false),
                form(12L, alice, FormStatus.RejectedWarden, LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 20), false)
        ));

        List<ReductionFormResDTO> list = adminService.getStudentReductions(1L);

        assertEquals(2, list.size());
        assertEquals(12L, list.get(0).getFormId());
        assertEquals(FormStatus.RejectedWarden, list.get(0).getCurrentStatus());
        ReductionFormResDTO approved = list.get(1);
        assertEquals(FormStatus.Approved, approved.getCurrentStatus());
        assertEquals(4L, approved.getTotalHolidays());
        assertEquals("Apr: 2, May: 2", approved.getMonthWiseHolidays());
    }

    @Test
    @DisplayName("Details of an unknown student are refused")
    void unknownStudent() {
        when(studentDetailsRepo.findById(99L)).thenReturn(Optional.empty());
        assertThrows(StudentNotFoundException.class, () -> adminService.getStudentReductions(99L));
    }
}
