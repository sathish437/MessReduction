package com.hostel.MessReduction.Config;

import com.hostel.MessReduction.Entity.SystemSettings;
import com.hostel.MessReduction.Repo.ExtraSubmissionRequestRepo;
import com.hostel.MessReduction.Repo.SystemSettingsRepo;
import com.hostel.MessReduction.Service.ActivityLogService;
import com.hostel.MessReduction.Service.ReductionFormService;
import com.hostel.MessReduction.utils.DateTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * The jobs of each midnight. The last day they finished is kept in the database, so when the
 * server was off at midnight, or a job failed, they run by themselves after start-up or at
 * the next check. Each one works from the dates in the data ("before today"), not from the
 * hour it runs: one run also covers several missed days, and a second run changes nothing.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DailyResetScheduler {

    static final String LAST_DAY = "JOB_DAILY_LAST_DAY";

    private final ExtraSubmissionRequestRepo extraSubmissionRequestRepo;
    private final ReductionFormService reductionFormService;
    private final ActivityLogService activityLogService;
    private final SystemSettingsRepo settings;

    // Midnight in the hostel's time zone, then every ten minutes in case that one was missed.
    @Scheduled(cron = "0 */10 * * * *", zone = DateTimeUtil.IST_ZONE_ID)
    @EventListener(ApplicationReadyEvent.class)
    public synchronized void runIfDue() {
        try {
            LocalDate today = DateTimeUtil.nowLocalDate();
            String last = settings.findById(LAST_DAY).map(SystemSettings::getSettingValue).orElse(null);
            if (today.toString().equals(last)) return;
            log.info("Daily jobs for {} (last finished: {})", today, last);
            boolean done = run("extra submission requests", this::closeUndecidedExtraRequests);
            done &= run("returned students' requests", reductionFormService::expireReductionForms);
            done &= run("archive", reductionFormService::cleanUpExpiredRequests);
            done &= run("history", activityLogService::expireLogs);
            // Recorded only when all are done: a restart in the middle runs them again.
            if (done) settings.save(new SystemSettings(LAST_DAY, today.toString()));
        } catch (Exception e) {
            log.error("Daily jobs could not run; they are tried again in ten minutes: {}", e.getMessage());
        }
    }

    /** An extra submission request counts only for the day it was sent. The counts themselves reset at the next request. */
    void closeUndecidedExtraRequests() {
        int closed = extraSubmissionRequestRepo.closeUndecidedBefore(DateTimeUtil.nowLocalDate().atStartOfDay(),
                "System (expired at midnight, not decided on the day it was asked)", DateTimeUtil.nowLocalDateTime());
        if (closed > 0) log.info("{} extra submission request(s) closed: not decided on their day", closed);
    }

    private static boolean run(String name, Runnable job) {
        try {
            job.run();
            return true;
        } catch (Exception e) {
            log.error("Daily job \"{}\" failed; it is tried again in ten minutes: {}", name, e.getMessage(), e);
            return false;
        }
    }
}
