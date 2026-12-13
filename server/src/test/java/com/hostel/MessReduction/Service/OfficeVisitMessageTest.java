package com.hostel.MessReduction.Service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class OfficeVisitMessageTest {

    @Test
    @DisplayName("The office-visit notice fits mr_app_notification.message (255 characters) and mentions the hall ticket")
    void fitsNotificationColumn() {
        String m = ReductionFormService.OFFICE_VISIT_MESSAGE;
        assertTrue(m.length() <= 255, "length " + m.length());
        assertTrue(m.contains("hall ticket"));
        assertTrue(m.contains("receipt"));
    }
}
