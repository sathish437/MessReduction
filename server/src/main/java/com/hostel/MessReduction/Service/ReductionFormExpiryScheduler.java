package com.hostel.MessReduction.Service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReductionFormExpiryScheduler {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ReductionFormExpiryScheduler.class);

    private final ReductionFormService reductionFormService;
    private final StaffCountJob staffCountJob;

    public ReductionFormExpiryScheduler(ReductionFormService reductionFormService, StaffCountJob staffCountJob) {
        this.reductionFormService = reductionFormService;
        this.staffCountJob = staffCountJob;
    }

    /**
     * What was missed while the server was off, in order: expiry, promotions, auto-approval,
     * then the staff count, so staff are told the right number. The midnight jobs are in
     * DailyResetScheduler.
     */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void catchUpAfterStart() {
        for (Runnable job : java.util.List.<Runnable>of(this::expireOverdueRequests, this::forwardPendingAfterPromotion,
                this::runAutoAcceptTasks, this::tellStaffWhatWaits)) {
            try {
                job.run();
            } catch (Exception e) {
                log.error("A job after start-up failed; it is tried again at its next time: {}", e.getMessage(), e);
            }
        }
    }

    /** A request not fully approved by the end of its leaving day expires (checked every minute). */
    @Scheduled(cron = "5 * * * * *", zone = "Asia/Kolkata")
    public synchronized void expireOverdueRequests() {
        reductionFormService.expireOverdueRequests();
    }

    /** Waiting requests follow a promoted student to the new year's deputy warden. */
    @Scheduled(cron = "30 */5 * * * *", zone = "Asia/Kolkata")
    public synchronized void forwardPendingAfterPromotion() {
        reductionFormService.forwardPendingAfterPromotion();
    }

    /** 9 AM, 12 noon, 3 PM and 6 PM: staff are told in the GCES Hostel app how many requests wait for them. */
    @Scheduled(cron = "${notification.staff-pending.cron:0 0 9,12,15,18 * * *}", zone = "Asia/Kolkata")
    public void tellStaffWhatWaits() {
        staffCountJob.runIfDue();
    }

    /** Makes up for the latest of those hours when it was missed (StaffCountJob). */
    @Scheduled(cron = "40 */5 * * * *", zone = "Asia/Kolkata")
    public void tellStaffIfMissed() {
        staffCountJob.runIfDue();
    }

    @Scheduled(cron = "0 */10 * * * *", zone = "Asia/Kolkata")
    public synchronized void runAutoAcceptTasks() {
        reductionFormService.autoDisableExpiredSettings();
        reductionFormService.autoApplyActiveSettings();
    }
}
