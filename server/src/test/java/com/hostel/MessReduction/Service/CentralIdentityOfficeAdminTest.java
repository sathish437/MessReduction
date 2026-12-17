package com.hostel.MessReduction.Service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CentralIdentityOfficeAdminTest {

    private static List<String> roles(List<CentralIdentityService.Assignment> a) {
        return a.stream().map(CentralIdentityService.Assignment::role).toList();
    }

    @Test
    @DisplayName("The hostel office administrator is Mess Reduction administrator and hostel office without an assignment")
    void officeAdminHoldsAdminAndOffice() {
        assertEquals(List.of("ADMIN", "OFFICE"), roles(CentralIdentityService.withOfficeAdmin("STAFF_ADMIN", List.of())));
        // Assigned responsibilities are kept and not repeated.
        var assigned = List.of(new CentralIdentityService.Assignment("OFFICE", null, null),
                new CentralIdentityService.Assignment("WARDEN", null, null));
        assertEquals(List.of("OFFICE", "WARDEN", "ADMIN"), roles(CentralIdentityService.withOfficeAdmin("staff_admin", assigned)));
    }

    @Test
    @DisplayName("Other staff hold only what GCES Office assigned them")
    void otherStaffOnlyAssigned() {
        assertEquals(List.of(), roles(CentralIdentityService.withOfficeAdmin("STAFF_NORMAL", List.of())));
        assertEquals(List.of(), roles(CentralIdentityService.withOfficeAdmin("DEV_ADMIN", List.of())));
        assertEquals(List.of(), roles(CentralIdentityService.withOfficeAdmin(null, List.of())));
        var dw = List.of(new CentralIdentityService.Assignment("DEPUTY_WARDEN", "MALE", 4));
        assertEquals(List.of("DEPUTY_WARDEN"), roles(CentralIdentityService.withOfficeAdmin("STAFF_WARDEN", dw)));
    }
}
