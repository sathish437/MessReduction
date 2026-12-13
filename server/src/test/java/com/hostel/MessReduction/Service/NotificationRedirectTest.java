package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.Entity.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Where a notification opens is decided by the recipient position's stored role, not its name. */
class NotificationRedirectTest {

    @Test
    @DisplayName("Redirects follow the position role")
    void redirectsFollowRole() {
        assertEquals("/warden", NotificationService.redirectFor(Role.Warden, null));
        assertEquals("/office", NotificationService.redirectFor(Role.Office, 5L));
        assertEquals("/deputy", NotificationService.redirectFor(Role.DeputyWarden, null));
        assertEquals("/deputy/request/42", NotificationService.redirectFor(Role.DeputyWarden, 42L));
        assertEquals("/admin", NotificationService.redirectFor(Role.ADMIN, null));
        assertEquals("/student-dashboard", NotificationService.redirectFor(null, 42L));
    }
}
