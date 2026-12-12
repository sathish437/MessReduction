package com.hostel.MessReduction.Config;

import com.hostel.MessReduction.Entity.ExtraSubmissionRequest;
import com.hostel.MessReduction.Entity.RequestStatus;
import com.hostel.MessReduction.Repo.ExtraSubmissionRequestRepo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class DailyResetScheduler {

    private final ExtraSubmissionRequestRepo extraSubmissionRequestRepo;

    // Midnight in the hostel's time zone, like the other schedulers.
    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Kolkata")
    public void resetExtraPermissions() {
        log.info("Running Daily Reset Scheduler for Extra Permissions");
        List<ExtraSubmissionRequest> pendingRequests = extraSubmissionRequestRepo.findByStatus(RequestStatus.PENDING);
        for (ExtraSubmissionRequest req : pendingRequests) {
            // Expire pending requests that were not processed today
            if (req.getCreatedAt().toLocalDate().isBefore(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDate())) {
                // The student's reason is kept as written; the decision says why it closed.
                req.setStatus(RequestStatus.REJECTED);
                req.setApprovedBy("System (expired at midnight, not decided on the day it was asked)");
                req.setApprovedAt(com.hostel.MessReduction.utils.DateTimeUtil.nowLocalDateTime());
                extraSubmissionRequestRepo.save(req);
            }
        }
        
        // Note: The dailySubmissionCount reset is handled lazily in ReductionFormService.checkSubmissionLimit
        // This avoids locking the entire StudentDetails table at midnight.
        log.info("Daily Reset Scheduler completed");
    }
}
