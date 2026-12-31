package com.hostel.MessReduction;

import com.hostel.MessReduction.Config.DailyResetScheduler;
import com.hostel.MessReduction.Config.TextColumnWidths;
import com.hostel.MessReduction.CustomException.BadRequestException;
import com.hostel.MessReduction.Entity.*;
import com.hostel.MessReduction.Repo.*;
import com.hostel.MessReduction.Service.*;
import com.hostel.MessReduction.utils.DateTimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.*;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** On a real database: reject reasons, the midnight jobs after days off, who is staff now, and the view-only administrator. */
@SpringBootTest
class MissedJobsAndLimitsTest {

    @Autowired private ReductionFormService requests;
    @Autowired private StaffPositionService positions;
    @Autowired private DailyResetScheduler daily;
    @Autowired private TextColumnWidths widths;
    @Autowired private ReductionFormRepo forms;
    @Autowired private ReductionFormHistoryRepo history;
    @Autowired private StudentDetailsRepo students;
    @Autowired private AppNotificationRepository bell;
    @Autowired private ActivityLogRepository logs;
    @Autowired private ExtraSubmissionRequestRepo extra;
    @Autowired private SystemSettingsRepo settings;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private WebApplicationContext web;
    @Autowired @Qualifier("springSecurityFilterChain") private jakarta.servlet.Filter security;

    private static final String LONG = "க".repeat(499) + "x";
    private String warden;

    @BeforeEach
    void warden() {
        warden = positions.wardenQueue(null).getUserName();
    }

    @AfterEach
    void clean() {
        logs.deleteAll();
        history.deleteAll();
        forms.deleteAll();
        extra.deleteAll();
        bell.deleteAll();
        students.deleteAll();
        settings.deleteById("JOB_DAILY_LAST_DAY");
    }

    private StudentDetails student(int n) {
        StudentDetails s = new StudentDetails();
        s.setName("Student " + n);
        s.setRegisterNo("83012419800" + n);
        s.setRollNo("24CS80" + n);
        s.setDepartment("CSE");
        s.setEmailId("s" + n + "@example.com");
        return students.save(s);
    }

    private ReductionForm waitingForWarden(int n) {
        ReductionForm f = new ReductionForm();
        f.setStudentDetails(student(n));
        f.setYear(3);
        f.setRoomNo("B-204");
        LocalDate leave = DateTimeUtil.nowLocalDate().plusDays(3);
        f.setLeaveDate(leave);
        f.setLeaveTime(LocalTime.of(17, 0));
        f.setArrivalDate(leave.plusDays(8));
        f.setArrivalTime(LocalTime.of(8, 0));
        f.setPresentDate(leave.minusDays(3));
        f.setTotalHolidays(4L);
        f.setReason("Pongal holidays");
        f.setCurrentStatus(FormStatus.PendingWarden);
        return forms.save(f);
    }

    private FormStatus statusOf(ReductionForm f) {
        return forms.findById(f.getFormId()).orElseThrow().getCurrentStatus();
    }

    @Test
    void aFiveHundredLetterReasonReachesTheStudentWhole() {
        assertEquals(500, LONG.length());
        ReductionForm one = waitingForWarden(1), two = waitingForWarden(2), three = waitingForWarden(3);

        requests.rejectWardenForm(one.getFormId(), "  " + LONG + "\n", warden);
        assertEquals(2, requests.rejectWardenBulk(List.of(two.getFormId(), three.getFormId()), LONG, warden).getRejected());

        for (ReductionForm f : List.of(one, two, three)) {
            ReductionForm now = forms.findById(f.getFormId()).orElseThrow();
            assertEquals(FormStatus.RejectedWarden, now.getCurrentStatus());
            assertEquals(LONG, now.getRejectReason());
            String reg = f.getStudentDetails().getRegisterNo();
            assertEquals("Your request was rejected.\nReason:\n" + LONG, bell.findByRecipientUsernameOrderByCreatedAtDesc(reg).get(0).getMessage());
        }
    }

    @Test
    void aLongerReasonIsRefusedInWordsAndNothingChanges() {
        ReductionForm one = waitingForWarden(1), two = waitingForWarden(2);

        String single = assertThrows(BadRequestException.class, () -> requests.rejectWardenForm(one.getFormId(), LONG + "y", warden)).getMessage();
        assertEquals("The reason is too long: 501 letters. Write at most 500 letters.", single);
        assertThrows(BadRequestException.class, () -> requests.rejectWardenBulk(List.of(one.getFormId(), two.getFormId()), LONG + "y", warden));

        assertEquals(List.of(FormStatus.PendingWarden, FormStatus.PendingWarden), List.of(statusOf(one), statusOf(two)));
        assertEquals(0, bell.count());
    }

    @Test
    void anOldNarrowColumnIsWidenedOnceAndAWideOneIsLeftAlone() {
        jdbc.execute("ALTER TABLE mr_app_notification ALTER COLUMN message SET DATA TYPE varchar(255)");
        jdbc.execute("ALTER TABLE mr_reduction_form ALTER COLUMN reject_reason SET DATA TYPE varchar(2000)");
        widths.run();
        widths.run();
        assertEquals(1000L, width("mr_app_notification", "message"));
        assertEquals(2000L, width("mr_reduction_form", "reject_reason"));
    }

    private Long width(String table, String column) {
        return jdbc.queryForObject("SELECT character_maximum_length FROM information_schema.columns WHERE table_name = ? AND column_name = ?", Long.class, table, column);
    }

    private ExtraSubmissionRequest extraRequest(StudentDetails s, RequestStatus status, int daysAgo) {
        ExtraSubmissionRequest e = new ExtraSubmissionRequest();
        e.setStudentDetails(s);
        e.setReason("One more");
        e.setStatus(status);
        e = extra.save(e);
        jdbc.update("UPDATE mr_extra_submission_request SET created_at = ? WHERE id = ?", DateTimeUtil.nowLocalDateTime().minusDays(daysAgo), e.getId());
        return e;
    }

    private RequestStatus statusOf(ExtraSubmissionRequest e) {
        return extra.findById(e.getId()).orElseThrow().getStatus();
    }

    @Test
    void afterSeveralDaysOffTheMidnightJobsCatchUpOnceADay() {
        StudentDetails s = student(1);
        ExtraSubmissionRequest old = extraRequest(s, RequestStatus.PENDING, 4), yesterday = extraRequest(s, RequestStatus.PENDING, 1);
        ExtraSubmissionRequest today = extraRequest(s, RequestStatus.PENDING, 0), approved = extraRequest(s, RequestStatus.APPROVED, 4);
        String day = DateTimeUtil.nowLocalDate().toString();
        settings.save(new SystemSettings("JOB_DAILY_LAST_DAY", DateTimeUtil.nowLocalDate().minusDays(4).toString()));

        daily.runIfDue();

        assertEquals(List.of(RequestStatus.REJECTED, RequestStatus.REJECTED, RequestStatus.PENDING, RequestStatus.APPROVED),
                List.of(statusOf(old), statusOf(yesterday), statusOf(today), statusOf(approved)));
        assertEquals(day, settings.findById("JOB_DAILY_LAST_DAY").orElseThrow().getSettingValue());
        LocalDateTime decidedAt = extra.findById(old.getId()).orElseThrow().getApprovedAt();

        settings.deleteById("JOB_DAILY_LAST_DAY"); // stopped before the day was recorded: runs again
        daily.runIfDue();
        assertEquals(decidedAt, extra.findById(old.getId()).orElseThrow().getApprovedAt());
        assertEquals(RequestStatus.PENDING, statusOf(today));
    }

    @Test
    void aFailedMidnightJobIsTriedAgainAndDoesNotStopTheOthers() {
        ReductionFormService failing = mock(ReductionFormService.class);
        org.mockito.Mockito.doThrow(new IllegalStateException("database busy")).doNothing().when(failing).expireReductionForms();
        ActivityLogService log = mock(ActivityLogService.class);
        DailyResetScheduler jobs = new DailyResetScheduler(extra, failing, log, settings);
        settings.deleteById("JOB_DAILY_LAST_DAY");

        jobs.runIfDue();
        org.mockito.Mockito.verify(log).expireLogs();
        assertTrue(settings.findById("JOB_DAILY_LAST_DAY").isEmpty());

        jobs.runIfDue();
        assertTrue(settings.findById("JOB_DAILY_LAST_DAY").isPresent());
        jobs.runIfDue();
        org.mockito.Mockito.verify(log, org.mockito.Mockito.times(2)).expireLogs();
    }

    @Test
    void staffAreReadFromTheResponsibilitiesOfThisMoment() {
        DriverManagerDataSource db = new DriverManagerDataSource("jdbc:h2:mem:central;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=YEAR", "sa", "");
        JdbcTemplate c = new JdbcTemplate(db);
        c.execute("CREATE TABLE users (id varchar(20), role varchar(30), is_enabled boolean, disabled_until timestamp)");
        c.execute("CREATE TABLE staff_app_roles (user_id varchar(20), app varchar(30), role varchar(30), gender varchar(10), year int, revoked_at timestamp)");
        c.execute("INSERT INTO users VALUES ('A','STAFF',true,null),('B','STAFF',true,null),('C','STAFF',false,null),('D','STAFF_ADMIN',true,null),('E','STUDENT',true,null),('F','STAFF',true,null)");
        c.execute("INSERT INTO staff_app_roles VALUES ('A','MESS_REDUCTION','DEPUTY_WARDEN','MALE',2,null),('A','MESS_REDUCTION','WARDEN',null,null,null),"
                + "('B','MESS_REDUCTION','WARDEN',null,1,now()),('C','MESS_REDUCTION','WARDEN',null,1,null),('F','OUTPASS','WARDEN',null,1,null)");

        Map<String, List<CentralIdentityService.Assignment>> people = new CentralIdentityService(mock(HostelDbReadService.class), db).activeStaffAssignments();

        assertEquals(java.util.Set.of("A", "D"), people.keySet());
        assertEquals(List.of(new CentralIdentityService.Assignment("DEPUTY_WARDEN", "MALE", 2), new CentralIdentityService.Assignment("WARDEN", null, null)), people.get("A"));
        assertTrue(people.get("D").stream().anyMatch(a -> a.role().equals("OFFICE")));
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/admin/students,200", "POST,/api/admin/students,403", "PUT,/api/admin/students/1,403", "DELETE,/api/admin/students/1,403",
            "PATCH,/api/admin/extra-requests/1,403", "POST,/api/departments,403", "DELETE,/api/departments/1,403",
            "PATCH,/api/hostelStaff/staff/office/1,403", "POST,/api/hostelStaff/staff/auto-accept,403", "POST,/api/student-form/extra-submission/1,403", "POST,/api/logs,403"})
    void theAdministratorOnlyViews(String method, String path, int expected) throws Exception {
        var admin = new UsernamePasswordAuthenticationToken("admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        int status = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build()
                .perform(request(HttpMethod.valueOf(method), path)
                        .requestAttr(RequestAttributeSecurityContextRepository.DEFAULT_REQUEST_ATTR_NAME, new SecurityContextImpl(admin)))
                .andReturn().getResponse().getStatus();
        assertEquals(expected, status);
    }
}
