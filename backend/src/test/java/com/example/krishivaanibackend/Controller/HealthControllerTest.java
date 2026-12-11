package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.service.HealthService;
import com.example.krishivaanibackend.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HealthController.class)
@AutoConfigureMockMvc(addFilters = false)
class HealthControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private HealthService healthService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void getHealth_returnsUp() throws Exception {
        when(healthService.getStatus()).thenReturn("KrishiVaani AI backend is running");

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.data.message").value("KrishiVaani AI backend is running"));
    }
}
