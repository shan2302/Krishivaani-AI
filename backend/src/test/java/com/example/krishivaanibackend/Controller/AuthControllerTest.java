package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.dto.AuthResponseDTO;
import com.example.krishivaanibackend.dto.LoginRequestDTO;
import com.example.krishivaanibackend.dto.RegisterRequestDTO;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.service.AuthService;
import com.example.krishivaanibackend.service.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class AuthControllerTest {

    @Autowired private MockMvc mockMvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @MockitoBean private AuthService authService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void register_validPayload_returnsToken() throws Exception {
        RegisterRequestDTO req = new RegisterRequestDTO();
        req.setName("Shantanu");
        req.setEmail("shan@kv.in");
        req.setPassword("Password123");

        when(authService.register(any(RegisterRequestDTO.class)))
                .thenReturn(new AuthResponseDTO("jwt-123", "Shantanu", "shan@kv.in", "User registered successfully"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-123"))
                .andExpect(jsonPath("$.email").value("shan@kv.in"));
    }

    @Test
    void register_invalidEmailAndShortPassword_returns400() throws Exception {
        RegisterRequestDTO req = new RegisterRequestDTO();
        req.setName("S");
        req.setEmail("bad-email");
        req.setPassword("123");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(authService);
    }

    @Test
    void login_validPayload_returnsToken() throws Exception {
        LoginRequestDTO req = new LoginRequestDTO();
        req.setEmail("shan@kv.in");
        req.setPassword("Password123");

        when(authService.login(any(LoginRequestDTO.class)))
                .thenReturn(new AuthResponseDTO("jwt-456", "Shantanu", "shan@kv.in", "User Logged in Successfully"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-456"));
    }

    @Test
    void login_duplicateOrMissingUserError_returns400WithMessage() throws Exception {
        LoginRequestDTO req = new LoginRequestDTO();
        req.setEmail("missing@kv.in");
        req.setPassword("Password123");

        when(authService.login(any(LoginRequestDTO.class)))
                .thenThrow(new IllegalArgumentException("User not found"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("User not found"));
    }
}
