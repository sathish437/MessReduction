package com.hostel.MessReduction;

import com.hostel.MessReduction.Entity.*;
import com.hostel.MessReduction.Repo.*;
import com.hostel.MessReduction.Service.ActivityLogService;
import com.hostel.MessReduction.Service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.*;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The queries behind "Clear all", the year list and the student's name in a reminder. */
@SpringBootTest
class NoticeQueriesTest {

    @Autowired private AppNotificationRepository bell;
    @Autowired private NotificationService notices;
    @Autowired private ActivityLogService logs;
    @Autowired private ReductionFormRepo forms;
    @Autowired private StudentDetailsRepo students;

    private Long notice(String user) {
        AppNotification n = new AppNotification();
        n.setRecipientUsername(user);
        n.setMessage("Your request has been approved.");
        n.setType("APPROVED");
        n.setRead(false);
        n.setCreatedAt(LocalDateTime.now());
        return bell.save(n).getId();
    }

    @Test
    void clearRemovesOnlyMyNoticesUpToTheNewestShown() {
        notice("clear-a");
        Long shown = notice("clear-a");
        notice("clear-b");
        Long later = notice("clear-a");

        assertEquals(2, notices.clear("clear-a", shown));

        assertEquals(List.of(later), bell.findByRecipientUsernameOrderByCreatedAtDesc("clear-a").stream().map(AppNotification::getId).toList());
        assertEquals(1, notices.getUnreadCount("clear-b"));
    }

    @Test
    void theYearListStartsThisYearWhenThereIsNoHistory() {
        assertEquals(LocalDate.now(ZoneId.of("Asia/Kolkata")).getYear(), logs.firstYear(Role.Warden));
    }

    @Test
    void aReminderCanReadTheStudentsNameAfterTheQuery() {
        StudentDetails s = new StudentDetails();
        s.setName("Kavin R");
        s.setRegisterNo("830124199001");
        s.setRollNo("24CS901");
        s.setDepartment("CSE");
        s.setEmailId("kavin@example.com");
        s = students.save(s);
        ReductionForm f = new ReductionForm();
        f.setStudentDetails(s);
        f.setYear(3);
        f.setRoomNo("B-204");
        f.setLeaveDate(LocalDate.of(2027, 1, 14));
        f.setLeaveTime(LocalTime.of(17, 0));
        f.setArrivalDate(LocalDate.of(2027, 1, 20));
        f.setArrivalTime(LocalTime.of(8, 0));
        f.setPresentDate(LocalDate.of(2027, 1, 12));
        f.setTotalHolidays(5L);
        f.setReason("Pongal holidays");
        f.setCurrentStatus(FormStatus.PendingWarden);
        f = forms.save(f);
        try {
            assertEquals("Kavin R", forms.findPendingFormsForUpdate(List.of(FormStatus.PendingWarden)).get(0).getStudentDetails().getName());
        } finally {
            forms.delete(f);
            students.delete(s);
        }
    }
}
