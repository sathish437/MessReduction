package com.hostel.MessReduction.Flow;

import com.hostel.MessReduction.Entity.FormStatus;
import com.hostel.MessReduction.Entity.Gender;
import com.hostel.MessReduction.Entity.ReductionForm;
import com.hostel.MessReduction.Entity.StudentDetails;
import com.hostel.MessReduction.Repo.ReductionFormHistoryRepo;
import com.hostel.MessReduction.Repo.ReductionFormRepo;
import com.hostel.MessReduction.Service.CentralIdentityService;
import com.hostel.MessReduction.Service.NotificationService;
import com.hostel.MessReduction.Service.ReductionFormService;
import com.hostel.MessReduction.utils.DateTimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Request expiry at the end of the leaving day, and the missing deputy warden block. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class RequestExpiryAndGapTest {

    @Mock private ReductionFormRepo reductionFormRepo;
    @Mock private ReductionFormHistoryRepo historyRepo;
    @Mock private NotificationService notificationService;
    @Mock private CentralIdentityService centralIdentityService;

    private ReductionFormService service;

    @BeforeEach
    void setUp() {
        service = new ReductionFormService(reductionFormRepo, null, historyRepo, null, notificationService,
                null, null, null, null);
        service.setCentralIdentityService(centralIdentityService);
        when(centralIdentityService.isAvailable()).thenReturn(true);
    }

    private ReductionForm pending(long id, FormStatus status, int leaveOffsetDays) {
        StudentDetails st = new StudentDetails();
        st.setRegisterNo("830100" + id);
        st.setGender(Gender.MALE);
        ReductionForm f = new ReductionForm();
        f.setFormId(id);
        f.setCurrentStatus(status);
        f.setActive(true);
        f.setYear(2);
        f.setStudentDetails(st);
        f.setLeaveDate(DateTimeUtil.nowLocalDate().plusDays(leaveOffsetDays));
        f.setArrivalDate(DateTimeUtil.nowLocalDate().plusDays(leaveOffsetDays + 6));
        return f;
    }

    @Test
    @DisplayName("A request not fully approved by the end of its leaving day expires and the student is told")
    void expiresAfterLeavingDay() {
        ReductionForm late = pending(1, FormStatus.PendingWarden, -1);
        ReductionForm today = pending(2, FormStatus.PendingDeputyWarden, 0);
        when(reductionFormRepo.findByCurrentStatusInAndIsActiveTrue(anyList())).thenReturn(List.of(late, today));

        assertEquals(1, service.expireOverdueRequests());

        assertEquals(FormStatus.Expired, late.getCurrentStatus());
        assertFalse(late.isActive());
        assertEquals(FormStatus.PendingDeputyWarden, today.getCurrentStatus(), "the leaving day itself is still open");
        verify(notificationService).createNotification(eq("8301001"), contains("expired"), eq("EXPIRED"), eq(1L));
        verify(historyRepo).save(argThat(h -> h.getToStatus() == FormStatus.Expired && h.getFromStatus() == FormStatus.PendingWarden));
    }

    @Test
    @DisplayName("Students of a hostel and year with no deputy warden are told why they cannot apply")
    void deputyWardenGap() {
        when(centralIdentityService.holdersOf("DEPUTY_WARDEN", "MALE", 3)).thenReturn(List.of());
        when(centralIdentityService.holdersOf("DEPUTY_WARDEN", "MALE", 2)).thenReturn(List.of("STF9"));

        String reason = service.deputyWardenGapReason(Gender.MALE, 3);
        assertNotNull(reason);
        assertTrue(reason.contains("Boys hostel, Year 3"));
        assertNull(service.deputyWardenGapReason(Gender.MALE, 2));
    }

    @Test
    @DisplayName("After a promotion a waiting request moves to the new year's deputy warden queue")
    void forwardsAfterPromotion() {
        ReductionForm f = pending(3, FormStatus.PendingWarden, 2);
        when(reductionFormRepo.findByCurrentStatusInAndIsActiveTrue(anyList())).thenReturn(List.of(f));
        when(centralIdentityService.currentYearByRegisterNo("8301003")).thenReturn(java.util.Optional.of(3));

        assertEquals(1, service.forwardPendingAfterPromotion());
        assertEquals(3, f.getYear());
        verify(historyRepo).save(argThat(h -> "Forwarded after promotion".equals(h.getEventType())));
    }

    @Test
    @DisplayName("Requests four months after the return are archived, never deleted")
    void oldRequestsAreArchivedNotDeleted() {
        when(reductionFormRepo.archiveArrivedBefore(any(), any())).thenReturn(3);

        service.cleanUpExpiredRequests();

        verify(reductionFormRepo).archiveArrivedBefore(eq(DateTimeUtil.nowLocalDate().minusMonths(4)), any());
        verify(reductionFormRepo, never()).deleteAll(anyList());
        verify(reductionFormRepo, never()).deleteAll();
        verify(reductionFormRepo, never()).delete(any(com.hostel.MessReduction.Entity.ReductionForm.class));
    }
}
