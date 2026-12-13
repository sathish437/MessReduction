package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.Role;
import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.Repo.StaffUsersRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Positions are work queues identified by role and scope. Their user names are stored keys only:
 * nothing may read meaning from them, and nothing is seeded at startup.
 */
@ExtendWith(MockitoExtension.class)
class StaffPositionServiceTest {

    @Mock
    private StaffUsersRepo repo;
    @Mock
    private PasswordEncoder passwordEncoder;

    private StaffPositionService service;

    @BeforeEach
    void setUp() {
        service = new StaffPositionService(repo, passwordEncoder);
        lenient().when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        lenient().when(repo.save(any(StaffUsers.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static StaffUsers row(long id, String name, Role role, Gender gender, Integer year) {
        StaffUsers s = new StaffUsers();
        s.setUserId(id);
        s.setUserName(name);
        s.setRole(role);
        s.setGender(gender);
        s.setYear(year);
        return s;
    }

    @Test
    @DisplayName("An existing deputy queue is found by hostel and year, whatever its name")
    void deputyQueueUsesExistingRowByScope() {
        StaffUsers existing = row(7L, "any-name-at-all", Role.DeputyWarden, Gender.FEMALE, 3);
        when(repo.findByRoleAndGenderAndYearOrderByUserIdAsc(Role.DeputyWarden, Gender.FEMALE, 3))
                .thenReturn(List.of(existing));

        assertSame(existing, service.deputyQueue(Gender.FEMALE, 3));
        verify(repo, never()).save(any());
    }

    @Test
    @DisplayName("A missing deputy queue is created on demand with the right scope and an undisclosed password")
    void deputyQueueIsCreatedOnDemand() {
        when(repo.findByRoleAndGenderAndYearOrderByUserIdAsc(Role.DeputyWarden, Gender.MALE, 2)).thenReturn(List.of());
        when(repo.existsByUserName(anyString())).thenReturn(false);

        StaffUsers created = service.deputyQueue(Gender.MALE, 2);

        assertEquals(Role.DeputyWarden, created.getRole());
        assertEquals(Gender.MALE, created.getGender());
        assertEquals(2, created.getYear());
        assertEquals("hashed", created.getPassword());
        verify(repo).save(created);
    }

    @Test
    @DisplayName("A created position never takes a user name that is already in use")
    void createdPositionAvoidsNameClash() {
        when(repo.findByRoleAndYearIsNullOrderByUserIdAsc(Role.Warden)).thenReturn(List.of());
        when(repo.existsByUserName("warden_all_years")).thenReturn(true);
        when(repo.existsByUserName("warden_all_years_2")).thenReturn(false);

        StaffUsers created = service.wardenQueue(null);

        assertEquals("warden_all_years_2", created.getUserName());
        assertNull(created.getYear());
    }

    @Test
    @DisplayName("The all-years warden queue is the warden row with no year")
    void wardenAllYearsQueueByScope() {
        StaffUsers allYears = row(3L, "warden", Role.Warden, null, null);
        when(repo.findByRoleAndYearIsNullOrderByUserIdAsc(Role.Warden)).thenReturn(List.of(allYears));

        assertSame(allYears, service.wardenQueue(null));
        verify(repo, never()).save(any());
    }

    @Test
    @DisplayName("Office and administrator queues reuse the oldest row of that role")
    void singleQueueUsesOldestRow() {
        StaffUsers newer = row(9L, "x2", Role.Office, null, null);
        StaffUsers older = row(4L, "x1", Role.Office, null, null);
        when(repo.findByRole(Role.Office)).thenReturn(List.of(newer, older));

        assertSame(older, service.singleQueue(Role.Office));
    }

    @Test
    @DisplayName("Assignments from GCES Office map to positions by role and scope")
    void positionsForAssignments() {
        StaffUsers deputy = row(1L, "d", Role.DeputyWarden, Gender.MALE, 1);
        StaffUsers warden = row(2L, "w", Role.Warden, null, 4);
        when(repo.findByRoleAndGenderAndYearOrderByUserIdAsc(Role.DeputyWarden, Gender.MALE, 1)).thenReturn(List.of(deputy));
        when(repo.findByRoleAndYearOrderByUserIdAsc(Role.Warden, 4)).thenReturn(List.of(warden));

        List<StaffPositionService.Position> positions = service.positionsFor(List.of(
                new CentralIdentityService.Assignment("DEPUTY_WARDEN", "male", 1),
                new CentralIdentityService.Assignment("WARDEN", null, 4),
                new CentralIdentityService.Assignment("DEPUTY_WARDEN", "MALE", 9),   // invalid year: ignored
                new CentralIdentityService.Assignment("UNKNOWN", null, null)));     // other role: ignored

        assertEquals(2, positions.size());
        assertEquals("Deputy Warden - Boys hostel, Year 1", positions.get(0).label());
        assertEquals("Warden - Year 4", positions.get(1).label());
    }

    @Test
    @DisplayName("holds() compares role and scope, never the position name")
    void holdsUsesRoleAndScope() {
        StaffUsers deputy = row(1L, "deputyWarden9", Role.DeputyWarden, Gender.FEMALE, 2);
        assertTrue(StaffPositionService.holds(
                List.of(new CentralIdentityService.Assignment("DEPUTY_WARDEN", "FEMALE", 2)), deputy));
        assertFalse(StaffPositionService.holds(
                List.of(new CentralIdentityService.Assignment("DEPUTY_WARDEN", "MALE", 2)), deputy));
        assertFalse(StaffPositionService.holds(
                List.of(new CentralIdentityService.Assignment("WARDEN", null, 2)), deputy));

        StaffUsers allYears = row(2L, "warden_year_3", Role.Warden, null, null);   // name says year 3; row says all years
        assertTrue(StaffPositionService.holds(
                List.of(new CentralIdentityService.Assignment("WARDEN", null, 0)), allYears));
        assertFalse(StaffPositionService.holds(
                List.of(new CentralIdentityService.Assignment("WARDEN", null, 3)), allYears));
        assertFalse(StaffPositionService.holds(List.of(), allYears));
    }

    @Test
    @DisplayName("Labels describe the scope in words")
    void labels() {
        assertEquals("Deputy Warden - Girls hostel, Year 3",
                StaffPositionService.label(row(1L, "a", Role.DeputyWarden, Gender.FEMALE, 3)));
        assertEquals("Warden - All years", StaffPositionService.label(row(1L, "b", Role.Warden, null, null)));
        assertEquals("Hostel Office", StaffPositionService.label(row(1L, "c", Role.Office, null, null)));
        assertEquals("Mess Reduction Administrator", StaffPositionService.label(row(1L, "d", Role.ADMIN, null, null)));
    }

    @Test
    @DisplayName("roleOf reads the stored role; unknown names are not positions")
    void roleOfReadsStoredRole() {
        when(repo.findByUserName("q")).thenReturn(Optional.of(row(1L, "q", Role.Office, null, null)));
        when(repo.findByUserName("student@example.com")).thenReturn(Optional.empty());

        assertEquals(Optional.of(Role.Office), service.roleOf("q"));
        assertEquals(Optional.empty(), service.roleOf("student@example.com"));
        assertEquals(Optional.empty(), service.roleOf(" "));
    }
}
