package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.CustomException.InvalidCredentialsException;
import com.hostel.MessReduction.CustomException.PositionChoiceRequiredException;
import com.hostel.MessReduction.DTO.ReqDTO.StaffUsersReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.StaffLoginResDTO;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.security.StaffJwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Staff sign-in against the central GCESHostel identity (staff ID + own password). */
@ExtendWith(MockitoExtension.class)
public class StaffAuthServiceTest {

    private static final String HASH = new BCryptPasswordEncoder(4).encode("own-password");

    @Mock
    private CentralIdentityService centralIdentityService;
    @Mock
    private StaffPositionService staffPositionService;
    @Mock
    private StaffJwtUtil staffJwtUtil;

    @InjectMocks
    private StaffAuthService staffAuthService;

    private StaffUsersReqDTO req;

    @BeforeEach
    void setUp() {
        req = new StaffUsersReqDTO();
        req.setUserName("STF012");
        req.setPassword("own-password");
    }

    private static CentralIdentityService.CentralUser staff(boolean enabled, boolean profileComplete) {
        return new CentralIdentityService.CentralUser("STF012", "A. Kumar", null, "kumar@gces.edu", HASH, "NONE",
                enabled, null, null, profileComplete, false, true, null, null, null);
    }

    private static StaffPositionService.Position position(String username, Role role, Gender gender, Integer year, String label) {
        StaffUsers s = new StaffUsers();
        s.setUserName(username);
        s.setRole(role);
        s.setGender(gender);
        s.setYear(year);
        return new StaffPositionService.Position(s, label);
    }

    @Test
    void login_singlePosition_issuesSessionForPersonInPosition() {
        var user = staff(true, true);
        var assignments = List.of(new CentralIdentityService.Assignment("DEPUTY_WARDEN", "MALE", 3));
        var pos = position("deputyWarden3", Role.DeputyWarden, Gender.MALE, 3, "Deputy Warden - Boys hostel, Year 3");
        when(centralIdentityService.findStaffByIdentifier("STF012")).thenReturn(Optional.of(user));
        when(centralIdentityService.activeAssignments("STF012")).thenReturn(assignments);
        when(staffPositionService.positionsFor(assignments)).thenReturn(List.of(pos));
        when(staffJwtUtil.generateToken(eq("deputyWarden3"), eq(Role.DeputyWarden), eq("STF012"), eq("A. Kumar"), anyString()))
                .thenReturn("jwt");

        StaffLoginResDTO res = staffAuthService.login(req);

        assertEquals("jwt", res.getToken());
        assertEquals("deputyWarden3", res.getUsername());
        assertEquals(Role.DeputyWarden, res.getRole());
        assertEquals("STF012", res.getStaffId());
        assertEquals("A. Kumar", res.getName());
        verify(staffJwtUtil).generateToken("deputyWarden3", Role.DeputyWarden, "STF012", "A. Kumar",
                CentralIdentityService.fingerprint(HASH));
    }

    @Test
    void login_wrongPassword_rejectedWithoutDetail() {
        when(centralIdentityService.findStaffByIdentifier("STF012")).thenReturn(Optional.of(staff(true, true)));
        req.setPassword("wrong");
        var ex = assertThrows(InvalidCredentialsException.class, () -> staffAuthService.login(req));
        assertEquals("Invalid staff ID or password.", ex.getMessage());
        verifyNoInteractions(staffJwtUtil, staffPositionService);
    }

    @Test
    void login_unknownStaff_rejected() {
        when(centralIdentityService.findStaffByIdentifier("STF012")).thenReturn(Optional.empty());
        assertThrows(InvalidCredentialsException.class, () -> staffAuthService.login(req));
        verifyNoInteractions(staffJwtUtil);
    }

    @Test
    void login_disabledAccount_blocked() {
        when(centralIdentityService.findStaffByIdentifier("STF012")).thenReturn(Optional.of(staff(false, true)));
        assertThrows(AccessDeniedException.class, () -> staffAuthService.login(req));
        verifyNoInteractions(staffJwtUtil);
    }

    @Test
    void login_firstTimeSetupNotDone_blocked() {
        when(centralIdentityService.findStaffByIdentifier("STF012")).thenReturn(Optional.of(staff(true, false)));
        var ex = assertThrows(AccessDeniedException.class, () -> staffAuthService.login(req));
        assertTrue(ex.getMessage().contains("first-time setup"));
    }

    @Test
    void login_noResponsibilities_denied() {
        when(centralIdentityService.findStaffByIdentifier("STF012")).thenReturn(Optional.of(staff(true, true)));
        when(centralIdentityService.activeAssignments("STF012")).thenReturn(List.of());
        when(staffPositionService.positionsFor(List.of())).thenReturn(List.of());
        assertThrows(AccessDeniedException.class, () -> staffAuthService.login(req));
        verifyNoInteractions(staffJwtUtil);
    }

    @Test
    void login_severalPositions_requiresChoice_thenChosenPositionIssued() {
        var user = staff(true, true);
        var assignments = List.of(
                new CentralIdentityService.Assignment("DEPUTY_WARDEN", "MALE", 3),
                new CentralIdentityService.Assignment("WARDEN", null, 3));
        var dw = position("deputyWarden3", Role.DeputyWarden, Gender.MALE, 3, "Deputy Warden - Boys hostel, Year 3");
        var w = position("warden3", Role.Warden, null, 3, "Warden - Year 3");
        when(centralIdentityService.findStaffByIdentifier("STF012")).thenReturn(Optional.of(user));
        when(centralIdentityService.activeAssignments("STF012")).thenReturn(assignments);
        when(staffPositionService.positionsFor(assignments)).thenReturn(List.of(dw, w));

        var choice = assertThrows(PositionChoiceRequiredException.class, () -> staffAuthService.login(req));
        assertEquals(2, choice.getPositions().size());

        req.setPosition("warden3");
        when(staffJwtUtil.generateToken(eq("warden3"), eq(Role.Warden), eq("STF012"), any(), any())).thenReturn("jwt-w");
        StaffLoginResDTO res = staffAuthService.login(req);
        assertEquals("warden3", res.getUsername());
        assertEquals(2, res.getPositions().size());
    }

    @Test
    void login_roleFilter_selectsMatchingPosition() {
        var user = staff(true, true);
        var assignments = List.of(
                new CentralIdentityService.Assignment("DEPUTY_WARDEN", "MALE", 3),
                new CentralIdentityService.Assignment("OFFICE", null, null));
        var dw = position("deputyWarden3", Role.DeputyWarden, Gender.MALE, 3, "Deputy Warden");
        var office = position("office", Role.Office, null, null, "Hostel Office");
        when(centralIdentityService.findStaffByIdentifier("STF012")).thenReturn(Optional.of(user));
        when(centralIdentityService.activeAssignments("STF012")).thenReturn(assignments);
        when(staffPositionService.positionsFor(assignments)).thenReturn(List.of(dw, office));
        when(staffJwtUtil.generateToken(eq("office"), eq(Role.Office), any(), any(), any())).thenReturn("jwt-o");

        req.setRole(Role.Office);
        assertEquals("office", staffAuthService.login(req).getUsername());

        req.setRole(Role.ADMIN);
        assertThrows(PositionChoiceRequiredException.class, () -> staffAuthService.login(req));
    }

    @Test
    void holds_matchesOnlyAssignedScope() {
        StaffUsers dw3 = position("deputyWarden3", Role.DeputyWarden, Gender.MALE, 3, "").staff();
        StaffUsers warden = position("warden", Role.Warden, null, null, "").staff();
        StaffUsers warden2 = position("warden2", Role.Warden, null, 2, "").staff();

        var dwMale3 = List.of(new CentralIdentityService.Assignment("DEPUTY_WARDEN", "MALE", 3));
        var dwFemale3 = List.of(new CentralIdentityService.Assignment("DEPUTY_WARDEN", "FEMALE", 3));
        var wardenAll = List.of(new CentralIdentityService.Assignment("WARDEN", null, 0));
        var wardenY2 = List.of(new CentralIdentityService.Assignment("WARDEN", null, 2));

        assertTrue(StaffPositionService.holds(dwMale3, dw3));
        assertFalse(StaffPositionService.holds(dwFemale3, dw3));
        assertFalse(StaffPositionService.holds(List.of(), dw3));
        assertTrue(StaffPositionService.holds(wardenAll, warden));
        assertFalse(StaffPositionService.holds(wardenAll, warden2));
        assertTrue(StaffPositionService.holds(wardenY2, warden2));
        assertFalse(StaffPositionService.holds(wardenY2, warden));
        assertFalse(StaffPositionService.holds(dwMale3, warden));
    }
}
