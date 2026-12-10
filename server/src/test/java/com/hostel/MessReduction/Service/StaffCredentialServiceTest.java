package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.DTO.ReqDTO.UpdateStaffCredentialReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.StaffCredentialResponseDTO;
import com.hostel.MessReduction.Entity.AuditLog;
import com.hostel.MessReduction.Entity.FormStatus;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.Repo.ActivityLogRepository;
import com.hostel.MessReduction.Repo.AuditLogRepo;
import com.hostel.MessReduction.Repo.AutoAcceptSettingsRepo;
import com.hostel.MessReduction.Repo.ReductionFormHistoryRepo;
import com.hostel.MessReduction.Repo.ReductionFormRepo;
import com.hostel.MessReduction.Repo.StaffUsersRepo;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
import com.hostel.MessReduction.Repo.SystemSettingsRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class StaffCredentialServiceTest {

    @Mock
    private StaffUsersRepo staffUsersRepo;

    @Mock
    private ReductionFormRepo reductionFormRepo;

    @Mock
    private AuditLogRepo auditLogRepo;

    @Mock
    private AutoAcceptSettingsRepo autoAcceptSettingsRepo;

    @Mock
    private StudentDetailsRepo studentDetailsRepo;

    @Mock
    private ReductionFormHistoryRepo reductionFormHistoryRepo;

    @Mock
    private ActivityLogRepository activityLogRepository;

    @Mock
    private SystemSettingsRepo systemSettingsRepo;

    @Mock
    private DepartmentService departmentService;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private com.hostel.MessReduction.security.StaffJwtUtil staffJwtUtil;

    @InjectMocks
    private AdminService adminService;

    private StaffUsers warden;
    private StaffUsers deputy;
    private StaffUsers office;

    @BeforeEach
    void setUp() {
        warden = new StaffUsers();
        warden.setUserId(1L);
        warden.setUserName("warden");
        warden.setPassword("$2a$10$encodedWardenPass");
        warden.setRole(Role.Warden);
        warden.setGmail("warden@gmail.com");
        warden.setPhoneNo("+917708988616");

        deputy = new StaffUsers();
        deputy.setUserId(2L);
        deputy.setUserName("deputyWarden1");
        deputy.setPassword("$2a$10$encodedDeputyPass");
        deputy.setRole(Role.DeputyWarden);
        deputy.setGender(Gender.MALE);
        deputy.setYear(1);
        deputy.setGmail("deputy1@gmail.com");

        office = new StaffUsers();
        office.setUserId(3L);
        office.setUserName("office");
        office.setPassword("$2a$10$encodedOfficePass");
        office.setRole(Role.Office);
        office.setGmail("office@gmail.com");
    }

    @Test
    void testGetStaffCredentials_Success() {
        // Arrange
        when(staffUsersRepo.findAll()).thenReturn(List.of(office, deputy, warden));

        // Act
        List<StaffCredentialResponseDTO> result = adminService.getStaffCredentials();

        // Assert
        assertNotNull(result);
        assertEquals(3, result.size());
        // Ordered: Warden -> DeputyWarden -> Office
        assertEquals(Role.Warden, result.get(0).getRole());
        assertEquals("warden", result.get(0).getUsername());
        assertEquals(Role.DeputyWarden, result.get(1).getRole());
        assertEquals("deputyWarden1", result.get(1).getUsername());
        assertEquals(Role.Office, result.get(2).getRole());
        assertEquals("office", result.get(2).getUsername());

        verify(staffUsersRepo, times(1)).findAll();
    }

    // Positions are work queues, not accounts (people sign in with their GCES Hostel staff ID):
    // only the notification contact details of a position can be edited here.

    @Test
    void testUpdateStaffCredential_ContactDetails_Success() {
        when(staffUsersRepo.findById(1L)).thenReturn(Optional.of(warden));

        UpdateStaffCredentialReqDTO req = new UpdateStaffCredentialReqDTO(
                "warden", null, "newwarden@gmail.com", "+919999888877");

        Map<String, Object> response = adminService.updateStaffCredential(1L, req);

        assertTrue((Boolean) response.get("success"));
        assertEquals("newwarden@gmail.com", warden.getGmail());
        assertEquals("+919999888877", warden.getPhoneNo());
        assertEquals("warden", warden.getUserName());
        assertEquals("$2a$10$encodedWardenPass", warden.getPassword());
        verify(staffUsersRepo, times(1)).save(warden);

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepo, times(1)).save(auditCaptor.capture());
        assertTrue(auditCaptor.getValue().getMessage().contains("position warden"));
        assertTrue(auditCaptor.getValue().getMessage().contains("Updated"));
    }

    @Test
    void testUpdateStaffCredential_UsernameChange_Rejected() {
        when(staffUsersRepo.findById(2L)).thenReturn(Optional.of(deputy));

        UpdateStaffCredentialReqDTO req = new UpdateStaffCredentialReqDTO("newDeputy", null, null, null);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> adminService.updateStaffCredential(2L, req));
        assertTrue(ex.getMessage().contains("Position names cannot be changed"));
        assertEquals("deputyWarden1", deputy.getUserName());
        verify(staffUsersRepo, never()).save(any());
        verifyNoInteractions(reductionFormRepo, autoAcceptSettingsRepo, auditLogRepo);
    }

    @Test
    void testUpdateStaffCredential_PasswordChange_Rejected() {
        when(staffUsersRepo.findById(3L)).thenReturn(Optional.of(office));

        UpdateStaffCredentialReqDTO req = new UpdateStaffCredentialReqDTO("office", "newpass123", null, null);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> adminService.updateStaffCredential(3L, req));
        assertTrue(ex.getMessage().contains("Positions have no password"));
        assertEquals("$2a$10$encodedOfficePass", office.getPassword());
        verify(staffUsersRepo, never()).save(any());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void testUpdateStaffCredential_UserNotFound_ThrowsBadRequestException() {
        when(staffUsersRepo.findById(999L)).thenReturn(Optional.empty());

        UpdateStaffCredentialReqDTO req = new UpdateStaffCredentialReqDTO("anyone", null, null, null);

        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> adminService.updateStaffCredential(999L, req));
        assertEquals("Staff position not found with ID: 999", ex.getMessage());
    }

    @Test
    void testUpdatePassword_ManagedCentrally() {
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> adminService.updatePassword("old", "new"));
        assertTrue(ex.getMessage().contains("GCES Hostel"));
        verifyNoInteractions(staffUsersRepo, passwordEncoder);
    }
}
