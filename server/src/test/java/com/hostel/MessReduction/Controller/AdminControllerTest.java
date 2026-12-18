package com.hostel.MessReduction.Controller;

import com.hostel.MessReduction.DTO.ResDTO.ReductionFormResDTO;
import com.hostel.MessReduction.Entity.FormStatus;
import com.hostel.MessReduction.Service.AdminService;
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

import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdminControllerTest {

    private MockMvc mockMvc;

    @Mock
    private AdminService adminService;

    @InjectMocks
    private AdminController adminController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(adminController).build();
    }

    @Test
    @DisplayName("A student's reduction history is listed read-only")
    void testStudentReductions() throws Exception {
        ReductionFormResDTO dto = new ReductionFormResDTO();
        dto.setFormId(7L);
        dto.setCurrentStatus(FormStatus.Approved);
        dto.setTotalHolidays(4L);
        dto.setMonthWiseHolidays("Apr: 2, May: 2");
        when(adminService.getStudentReductions(5L)).thenReturn(List.of(dto));

        mockMvc.perform(get("/api/admin/students/5/reductions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].formId").value(7))
                .andExpect(jsonPath("$[0].totalHolidays").value(4))
                .andExpect(jsonPath("$[0].monthWiseHolidays").value("Apr: 2, May: 2"));
    }

    @Test
    @DisplayName("The administrator area has no write endpoints: students, extra requests, settings, positions and truncate are gone")
    void testNoWriteEndpoints() throws Exception {
        mockMvc.perform(post("/api/admin/students").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(put("/api/admin/students/5").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/admin/students/5")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(get("/api/admin/extra-submissions")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/admin/extra-submissions/10/approve")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/settings")).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/admin/settings/reminder-offset").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/staff-credentials")).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/admin/staff-credentials/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/admin/profile/password").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/admin/truncate-transactional-data")).andExpect(status().isNotFound());
        verifyNoInteractions(adminService);
    }
}
