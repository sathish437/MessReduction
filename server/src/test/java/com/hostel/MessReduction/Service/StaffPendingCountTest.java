package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.Entity.*;
import com.hostel.MessReduction.Repo.*;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Staff are told how many requests wait, at set hours, and never about each single request. */
class StaffPendingCountTest {

    private final StaffUsersRepo staff = mock(StaffUsersRepo.class);
    private final AppNotificationRepository bell = mock(AppNotificationRepository.class);
    private final HostelInboxNotifier phone = mock(HostelInboxNotifier.class);
    private final PushNotificationService push = mock(PushNotificationService.class);
    private final CentralIdentityService central = mock(CentralIdentityService.class);
    private final SystemSettingsRepo settings = mock(SystemSettingsRepo.class);
    private final ReductionFormRepo forms = mock(ReductionFormRepo.class);
    private final ExtraSubmissionRequestRepo extra = mock(ExtraSubmissionRequestRepo.class);
    private final NotificationService notices = notices();

    private NotificationService notices() {
        return new NotificationService(bell, staff, push, mock(BatchNotificationService.class),
                mock(FirebaseNotificationService.class), Runnable::run, forms, phone);
    }

    private static StaffUsers position(String key, Role role, Gender gender, Integer year) {
        StaffUsers p = new StaffUsers();
        p.setUserName(key);
        p.setRole(role);
        p.setGender(gender);
        p.setYear(year);
        return p;
    }

    private static ReductionForm form(FormStatus status, String deputy, int year) {
        ReductionForm f = new ReductionForm();
        f.setCurrentStatus(status);
        f.setAssignedDeputyWarden(deputy);
        f.setYear(year);
        return f;
    }

    @Test
    void aSingleRequestIsOnlyInTheBell() {
        when(staff.findByUserName("dw4")).thenReturn(Optional.of(position("dw4", Role.DeputyWarden, Gender.MALE, 4)));

        notices.createNotification("dw4", "You have a new request pending.", "NORMAL_REQUEST", 7L);
        notices.createNotificationsBatch(List.of(
                new NotificationService.BatchNotificationItem("dw4", "New request pending.", "NORMAL_REQUEST", 8L, "DeputyWarden")));

        verify(bell).save(any());
        verify(bell).saveAll(argThat(all -> ((List<?>) all).size() == 1));
        verify(phone, never()).sendToStudent(any(), any(), any(), any(), any());
        verify(phone, never()).deliverToStaff(any(), any(), any(), any(), any());
        verifyNoInteractions(push);
    }

    @Test
    void aStudentStillGetsEveryNotice() {
        notices.createNotification("830124104901", "Your request has been approved.", "APPROVED", 7L);
        notices.createNotificationsBatch(List.of(
                new NotificationService.BatchNotificationItem("830124104902", "Rejected", "REJECTED", 8L, "STUDENT")));

        verify(phone).sendToStudent(eq("830124104901"), eq("APPROVED"), any(), any(), eq(7L));
        verify(phone).sendToStudent(eq("830124104902"), eq("REJECTED"), any(), any(), eq(8L));
    }

    private static CentralIdentityService.Assignment duty(String role, String gender, Integer year) {
        return new CentralIdentityService.Assignment(role, gender, year);
    }

    /** The real position rules over an empty table: every queue is created when first needed. */
    private ReductionFormService service() {
        when(staff.save(any())).thenAnswer(i -> i.getArgument(0));
        ReductionFormService service = new ReductionFormService(forms, null, null, null, notices, staff, null, null, null,
                null, null, new StaffPositionService(staff, mock(org.springframework.security.crypto.password.PasswordEncoder.class)));
        service.setCentralIdentityService(central);
        service.setExtraRequests(extra);
        return service;
    }

    private void waiting(ReductionForm... all) {
        when(forms.findByCurrentStatusInAndIsActiveTrue(any())).thenReturn(new ArrayList<>(List.of(all)));
    }

    @Test
    void peopleAreToldFromTheirResponsibilitiesNowEvenBeforeTheirFirstSignIn() {
        Map<String, List<CentralIdentityService.Assignment>> people = new LinkedHashMap<>();
        people.put("NEW1", List.of(duty("DEPUTY_WARDEN", "MALE", 4)));
        people.put("NEW2", List.of(duty("WARDEN", null, null)));
        people.put("NEW3", List.of(duty("WARDEN", null, 2)));
        when(central.activeStaffAssignments()).thenReturn(people);
        waiting(form(FormStatus.PendingDeputyWarden, "deputy_warden_male_year_4", 4), form(FormStatus.PendingDeputyWarden, "deputy_warden_male_year_4", 4),
                form(FormStatus.PendingWarden, "deputy_warden_male_year_4", 4));

        var told = service().staffPendingCounts();

        assertEquals(List.of("NEW1", "NEW2"), told.stream().map(ReductionFormService.StaffCount::userId).toList());
        assertEquals("2 requests pending", told.get(0).title());
        assertEquals("2 mess reduction requests are waiting for you as Deputy Warden for Final Year Boys.\n"
                + "A request not approved by the end of its leaving day expires.", told.get(0).text());
        assertTrue(told.get(1).text().startsWith("1 mess reduction request is waiting for you as Warden for All Years."));
    }

    @Test
    void someoneWithSeveralResponsibilitiesGetsOneNoticeAndEachRequestCountsOnce() {
        when(central.activeStaffAssignments()).thenReturn(Map.of("STF1",
                List.of(duty("WARDEN", null, null), duty("WARDEN", null, 2), duty("DEPUTY_WARDEN", "FEMALE", 1))));
        waiting(form(FormStatus.PendingWarden, "x", 2), form(FormStatus.PendingDeputyWarden, "deputy_warden_female_year_1", 1));

        var told = service().staffPendingCounts();

        assertEquals(1, told.size());
        assertEquals("2 requests pending", told.get(0).title());
        assertTrue(told.get(0).text().contains("Warden for 2nd Year.") && told.get(0).text().contains("Deputy Warden for 1st Year Girls."));
    }

    @Test
    void extraRequestsAreTheOfficesNeverTheAdministrators() {
        Map<String, List<CentralIdentityService.Assignment>> people = new LinkedHashMap<>();
        people.put("ADM", List.of(duty("ADMIN", null, null)));
        people.put("OFF", List.of(duty("OFFICE", null, null)));
        when(central.activeStaffAssignments()).thenReturn(people);
        waiting();
        when(extra.countByStatusAndCreatedAtGreaterThanEqual(eq(RequestStatus.PENDING), any())).thenReturn(1L);

        var told = service().staffPendingCounts();

        assertEquals(List.of(new ReductionFormService.StaffCount("OFF", "1 request pending",
                "1 extra submission request is waiting for the Hostel Office. Decide in GCES Office before midnight.")), told);
    }

    @Test
    void anExtraRequestIsPutInTheOfficesBellOnly() {
        StudentDetailsRepo students = mock(StudentDetailsRepo.class);
        StudentDetails s = new StudentDetails();
        s.setName("Kavin R");
        when(students.findById(1L)).thenReturn(Optional.of(s));
        when(extra.save(any())).thenAnswer(i -> i.getArgument(0));
        when(staff.findByRole(Role.Office)).thenReturn(List.of(position("hostel_office", Role.Office, null, null)));
        when(staff.findByUserName("hostel_office")).thenReturn(Optional.of(position("hostel_office", Role.Office, null, null)));

        new ExtraSubmissionService(extra, students, notices, new StaffPositionService(staff, null)).requestExtraSubmission(1L, "Family function");

        verify(bell).save(argThat(n -> n.getRecipientUsername().equals("hostel_office") && n.getMessage().contains("Kavin R")));
        verify(staff, never()).findByRole(Role.ADMIN);
        verify(phone, never()).deliverToStaff(any(), any(), any(), any(), any());
    }

    // The hours: 9, 12, 3 and 6.

    private static final LocalDateTime DAY = LocalDateTime.of(2027, 1, 11, 0, 0);
    private final Map<String, String> saved = new HashMap<>();
    private final ReductionFormService counts = mock(ReductionFormService.class);

    @org.junit.jupiter.api.BeforeEach
    void theDatabaseRemembers() {
        when(settings.findById(any())).thenAnswer(i -> Optional.ofNullable(saved.get(i.<String>getArgument(0))).map(v -> new SystemSettings(i.getArgument(0), v)));
        when(settings.save(any())).thenAnswer(i -> {
            SystemSettings s = i.getArgument(0);
            saved.put(s.getSettingKey(), s.getSettingValue());
            return s;
        });
        when(phone.isConfigured()).thenReturn(true);
        when(counts.staffPendingCounts()).thenReturn(List.of(
                new ReductionFormService.StaffCount("STF1", "1 request pending", "a"), new ReductionFormService.StaffCount("STF2", "1 request pending", "b")));
    }

    /** A new job each time, as after a restart: only the database remembers. */
    private StaffCountJob job() {
        return new StaffCountJob(counts, phone, settings, "0 0 9,12,15,18 * * *");
    }

    @Test
    void afterADayOffOnlyTheLatestMissedHourIsSentAndOnlyOnce() {
        when(phone.deliverToStaff(any(), any(), any(), any(), any())).thenReturn(true);

        job().runIfDue(DAY.plusHours(16));
        job().runIfDue(DAY.plusHours(16).plusMinutes(5));

        verify(phone, times(1)).deliverToStaff(eq("STF1"), eq("PENDING_COUNT"), any(), any(), eq("mr-count:2027-01-11T15:00:STF1"));
        verify(phone, times(2)).deliverToStaff(any(), any(), any(), any(), any());

        job().runIfDue(DAY.plusHours(18));
        verify(phone).deliverToStaff(eq("STF1"), any(), any(), any(), eq("mr-count:2027-01-11T18:00:STF1"));
    }

    @Test
    void neverAtNightAndNeverYesterdaysHour() {
        job().runIfDue(DAY.plusHours(21));
        job().runIfDue(DAY.plusHours(23));
        job().runIfDue(DAY.plusDays(1).plusHours(2));
        job().runIfDue(DAY.plusDays(1).plusHours(8).plusMinutes(59));

        verify(phone, never()).deliverToStaff(any(), any(), any(), any(), any());
        assertTrue(saved.isEmpty());
    }

    @Test
    void stoppedInTheMiddleTheSameHourIsTriedAgainWithTheSameKeys() {
        when(phone.deliverToStaff(eq("STF1"), any(), any(), any(), any())).thenReturn(true);
        when(phone.deliverToStaff(eq("STF2"), any(), any(), any(), any())).thenReturn(false, true);

        job().runIfDue(DAY.plusHours(9));
        assertTrue(saved.isEmpty(), "an hour someone did not get is not finished");
        job().runIfDue(DAY.plusHours(9).plusMinutes(5));

        // The GCES Hostel server keeps one notice for each key.
        verify(phone, times(2)).deliverToStaff(eq("STF1"), any(), any(), any(), eq("mr-count:2027-01-11T09:00:STF1"));
        assertEquals("2027-01-11T09:00", saved.get(StaffCountJob.LAST_HOUR));
    }

    @Test
    void onlyAtNineTwelveThreeAndSix() throws Exception {
        String cron = ReductionFormExpiryScheduler.class.getMethod("tellStaffWhatWaits").getAnnotation(Scheduled.class).cron();
        CronExpression at = CronExpression.parse(cron.substring(cron.indexOf(':') + 1, cron.length() - 1));
        LocalDateTime t = LocalDateTime.of(2027, 1, 1, 18, 0);
        List<Integer> hours = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            t = at.next(t);
            hours.add(t.getHour());
        }
        assertEquals(List.of(9, 12, 15, 18, 9), hours);
    }
}
