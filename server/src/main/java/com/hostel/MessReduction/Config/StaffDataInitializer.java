package com.hostel.MessReduction.Config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class StaffDataInitializer implements CommandLineRunner {

    private final com.hostel.MessReduction.Repo.SystemSettingsRepo systemSettingsRepo;

    @Override
    public void run(String... args) {
        log.info("Checking default system settings...");

        // Ensure default system settings exist without overwriting saved values
        if (systemSettingsRepo.findById("REMINDER_BEFORE_ARRIVAL_DAYS").isEmpty()) {
            systemSettingsRepo.save(new com.hostel.MessReduction.Entity.SystemSettings("REMINDER_BEFORE_ARRIVAL_DAYS", "3"));
            log.info("Initialized default REMINDER_BEFORE_ARRIVAL_DAYS = 3");
        }
        if (systemSettingsRepo.findById("HOLIDAY_DEDUCTION_DAYS").isEmpty()) {
            systemSettingsRepo.save(new com.hostel.MessReduction.Entity.SystemSettings("HOLIDAY_DEDUCTION_DAYS", "3"));
            log.info("Initialized default HOLIDAY_DEDUCTION_DAYS = 3");
        }
        if (systemSettingsRepo.findById("DAILY_SUBMISSION_LIMIT").isEmpty()) {
            systemSettingsRepo.save(new com.hostel.MessReduction.Entity.SystemSettings("DAILY_SUBMISSION_LIMIT", "3"));
            log.info("Initialized default DAILY_SUBMISSION_LIMIT = 3");
        }

        // No positions are created here. Each position (deputy warden per hostel and year,
        // wardens, hostel office, administrator) is created when the hostel office assigns
        // someone to it in GCES Office, or when a request first needs its queue. Existing
        // positions and their history are kept as they are.
        log.info("System settings checked");
    }
}
