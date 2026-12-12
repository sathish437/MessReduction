package com.hostel.MessReduction.Controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hostel.MessReduction.Service.AdminService;
import com.hostel.MessReduction.Service.ExtraSubmissionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdminControllerTest {

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @Mock
    private AdminService adminService;

    @Mock
    private ExtraSubmissionService extraSubmissionService;

    @InjectMocks
    private AdminController adminController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(adminController).build();
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
    }

    @Test
    @DisplayName("Students are managed in GCES Office: create, update, delete and bulk delete return 410")
    void testStudentWritesRetired() throws Exception {
        mockMvc.perform(post("/api/admin/students").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("GCES Office")));
        mockMvc.perform(put("/api/admin/students/5").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isGone());
        mockMvc.perform(delete("/api/admin/students/5")).andExpect(status().isGone());
        mockMvc.perform(post("/api/admin/students/bulk-delete").contentType(MediaType.APPLICATION_JSON).content("[1,2]"))
                .andExpect(status().isGone());
        verifyNoInteractions(adminService);
    }

    @Test
    @DisplayName("Extra requests are decided in GCES Office: approve, reject and bulk decisions return 410")
    void testExtraDecisionsRetired() throws Exception {
        mockMvc.perform(post("/api/admin/extra-submissions/10/approve"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("GCES Office")));
        mockMvc.perform(post("/api/admin/extra-submissions/10/reject")).andExpect(status().isGone());
        mockMvc.perform(post("/api/admin/extra-submissions/bulk-approve").contentType(MediaType.APPLICATION_JSON).content("[1]"))
                .andExpect(status().isGone());
        mockMvc.perform(post("/api/admin/extra-submissions/bulk-reject").contentType(MediaType.APPLICATION_JSON).content("[1]"))
                .andExpect(status().isGone());
        verifyNoInteractions(extraSubmissionService);
    }

    @Test
    @DisplayName("Truncating all Mess Reduction data is retired and touches nothing")
    void testTruncateRetired() throws Exception {
        mockMvc.perform(post("/api/admin/truncate-transactional-data"))
                .andExpect(status().isGone());
        verifyNoInteractions(adminService);
    }

    @Test
    @DisplayName("WF-HAPPY-16: PUT /api/admin/settings/reminder-offset is retired (managed in GCES Office)")
    void testUpdateReminderOffset() throws Exception {
        mockMvc.perform(put("/api/admin/settings/reminder-offset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reminderDays", 2))))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("GCES Office")));
        verifyNoInteractions(adminService);
    }

    @Test
    @DisplayName("WF-HAPPY-17: GET /api/admin/settings returns all settings")
    void testGetSystemSettings() throws Exception {
        when(adminService.getReminderOffsetDays()).thenReturn(3);
        when(adminService.getHolidayDeductionDays()).thenReturn(3);
        when(adminService.getDailySubmissionLimit()).thenReturn(4);

        mockMvc.perform(get("/api/admin/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reminderDays").value(3))
                .andExpect(jsonPath("$.deductionDays").value(3))
                .andExpect(jsonPath("$.dailySubmissionLimit").value(4));
    }

    @Test
    @DisplayName("WF-HAPPY-19: GET holiday-deduction; PUT is retired (managed in GCES Office)")
    void testHolidayDeductionSettings() throws Exception {
        when(adminService.getHolidayDeductionDays()).thenReturn(3);

        mockMvc.perform(get("/api/admin/settings/holiday-deduction"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deductionDays").value(3));

        mockMvc.perform(put("/api/admin/settings/holiday-deduction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deductionDays", 5))))
                .andExpect(status().isGone());
    }
}
