package com.hostel.MessReduction.Controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hostel.MessReduction.DTO.ReqDTO.DepartmentReqDTO;
import com.hostel.MessReduction.DTO.ResDTO.DepartmentResDTO;
import com.hostel.MessReduction.Service.DepartmentService;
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
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class DepartmentControllerTest {

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @Mock
    private DepartmentService departmentService;

    @InjectMocks
    private DepartmentController departmentController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(departmentController).build();
        objectMapper = new ObjectMapper();
    }

    @Test
    @DisplayName("Departments are managed in GCES Office: POST, PUT and PATCH return 410 and change nothing")
    void testDepartmentWritesRetired() throws Exception {
        mockMvc.perform(post("/api/departments").contentType(MediaType.APPLICATION_JSON).content("{\"departmentCode\":\"CSE\"}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("GCES Office")));
        mockMvc.perform(put("/api/departments/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isGone());
        mockMvc.perform(patch("/api/departments/1/status").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isActive", false))))
                .andExpect(status().isGone());
        org.mockito.Mockito.verifyNoInteractions(departmentService);
    }

    @Test
    @DisplayName("WF-STATE-20: GET /api/departments/active returns only active departments")
    void testGetActiveDepartments() throws Exception {
        DepartmentResDTO dept = DepartmentResDTO.builder()
                .id(1L)
                .departmentCode("CSE")
                .isActive(true)
                .build();

        when(departmentService.getActiveDepartments()).thenReturn(List.of(dept));

        mockMvc.perform(get("/api/departments/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].departmentCode").value("CSE"))
                .andExpect(jsonPath("$[0].isActive").value(true));
    }
}
