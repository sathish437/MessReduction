package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.Entity.StaffUsers;
import com.hostel.MessReduction.Repo.PushSubscriptionRepository;
import com.hostel.MessReduction.Repo.StaffUsersRepo;
import com.hostel.MessReduction.Repo.StudentDetailsRepo;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Staff positions never get a Mess Reduction browser push: staff are told in the GCES Hostel app. */
class StaffPushGuardTest {

    @Test
    void noBrowserPushForAStaffPosition() throws Exception {
        PushSubscriptionRepository subs = mock(PushSubscriptionRepository.class);
        StaffUsersRepo staff = mock(StaffUsersRepo.class);
        when(staff.findByUserName("deputyWarden1")).thenReturn(Optional.of(new StaffUsers()));
        PushNotificationService service = new PushNotificationService(subs, mock(StudentDetailsRepo.class), null, staff);
        ReflectionTestUtils.setField(service, "pushService", mock(nl.martijndwars.webpush.PushService.class));

        service.sendPushNotification("deputyWarden1", "New request", "A request is waiting", "/", 1L);
        Thread.sleep(200);

        verify(subs, never()).findByUsername(anyString());
    }
}
