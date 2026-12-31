package com.hostel.MessReduction.Service;

import com.hostel.MessReduction.Entity.SystemSettings;
import com.hostel.MessReduction.Repo.SystemSettingsRepo;
import com.hostel.MessReduction.utils.DateTimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Tells each staff member in the GCES Hostel app how many requests wait for them, at the set
 * hours. The last hour told is kept in the database: when the server was off at an hour (or
 * the GCES Hostel server did not answer), only the latest hour of the same day is made up
 * for, and never at night. If the server stops in the middle, the hour is sent again, but
 * each notice carries its hour and person, so nobody gets it twice.
 */
@Component
public class StaffCountJob {

    private static final Logger log = LoggerFactory.getLogger(StaffCountJob.class);
    static final String LAST_HOUR = "JOB_STAFF_COUNT_LAST_HOUR";
    static final LocalTime NIGHT = LocalTime.of(21, 0);

    private final ReductionFormService requests;
    private final HostelInboxNotifier inbox;
    private final SystemSettingsRepo settings;
    private final String cron;

    public StaffCountJob(ReductionFormService requests, HostelInboxNotifier inbox, SystemSettingsRepo settings,
                         @Value("${notification.staff-pending.cron:0 0 9,12,15,18 * * *}") String cron) {
        this.requests = requests;
        this.inbox = inbox;
        this.settings = settings;
        this.cron = cron;
    }

    public void runIfDue() {
        runIfDue(DateTimeUtil.nowLocalDateTime());
    }

    synchronized void runIfDue(LocalDateTime now) {
        try {
            LocalDateTime hour = latestHour(cron, now);
            if (hour == null || !now.toLocalTime().isBefore(NIGHT) || !inbox.isConfigured()) return;
            String last = settings.findById(LAST_HOUR).map(SystemSettings::getSettingValue).orElse(null);
            if (last != null && !LocalDateTime.parse(last).isBefore(hour)) return;
            boolean all = true;
            for (ReductionFormService.StaffCount c : requests.staffPendingCounts()) {
                all &= inbox.deliverToStaff(c.userId(), "PENDING_COUNT", c.title(), c.text(), "mr-count:" + hour + ":" + c.userId());
            }
            if (all) settings.save(new SystemSettings(LAST_HOUR, hour.toString()));
        } catch (Exception e) {
            log.warn("Staff were not told how many requests wait; tried again in a few minutes: {}", e.getMessage());
        }
    }

    /** The latest set hour of today that has come, or null. */
    static LocalDateTime latestHour(String cron, LocalDateTime now) {
        if (!CronExpression.isValidExpression(cron)) return null; // "-" switches the notice off
        CronExpression at = CronExpression.parse(cron);
        LocalDateTime latest = null;
        LocalDateTime next = at.next(now.toLocalDate().atStartOfDay().minusSeconds(1));
        while (next != null && !next.isAfter(now)) {
            latest = next;
            next = at.next(next);
        }
        return latest;
    }
}
