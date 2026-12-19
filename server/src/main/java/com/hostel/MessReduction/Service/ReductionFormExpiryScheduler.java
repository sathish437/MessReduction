package com.hostel.MessReduction.Service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReductionFormExpiryScheduler {

    private final ReductionFormService reductionFormService;

    public ReductionFormExpiryScheduler(ReductionFormService reductionFormService) {
        this.reductionFormService = reductionFormService;
    }

    @Scheduled(cron = "0 0 0 * * ?", zone = "Asia/Kolkata")
    public void expireReductionForms() {
        reductionFormService.expireReductionForms();
        reductionFormService.cleanUpExpiredRequests();
    }

    /** A request not fully approved by the end of its leaving day expires (checked every minute). */
    @Scheduled(cron = "5 * * * * *", zone = "Asia/Kolkata")
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void expireOverdueRequests() {
        reductionFormService.expireOverdueRequests();
    }

    /** Waiting requests follow a promoted student to the new year's deputy warden. */
    @Scheduled(cron = "30 */5 * * * *", zone = "Asia/Kolkata")
    public void forwardPendingAfterPromotion() {
        reductionFormService.forwardPendingAfterPromotion();
    }

    /** Morning summary to staff in the GCES Hostel app: how many requests wait for them. */
    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Kolkata")
    public void dailyStaffSummary() {
        reductionFormService.sendDailyStaffSummary();
    }

    @Scheduled(cron = "0 */10 * * * *", zone = "Asia/Kolkata")
    public void runAutoAcceptTasks() {
        reductionFormService.autoDisableExpiredSettings();
        reductionFormService.autoApplyActiveSettings();
    }
}
