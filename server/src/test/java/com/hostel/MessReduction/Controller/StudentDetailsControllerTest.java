package com.hostel.MessReduction.Controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;


import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StudentDetailsControllerTest {

    private MockMvc mockMvc;

    private final StudentDetailsController studentDetailsController = new StudentDetailsController();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(studentDetailsController).build();
    }

    @Test
    @DisplayName("POST /api/student/reg is retired: records come from the central GCES Hostel identity")
    void testRegisterStudent_Retired() throws Exception {
        mockMvc.perform(post("/api/student/reg")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerNo\":\"730421104001\"}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("POST /api/student/complete-profile is closed: student details come from the hostel records")
    void testCompleteProfile_Closed() throws Exception {
        mockMvc.perform(post("/api/student/complete-profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNo\":\"9876543210\",\"rollNo\":\"830124104999\"}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("tell the hostel office")));
    }
}
