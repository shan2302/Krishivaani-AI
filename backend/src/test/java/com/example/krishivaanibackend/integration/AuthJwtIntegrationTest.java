package com.example.krishivaanibackend.integration;

import com.example.krishivaanibackend.dto.DocumentUploadRequestDTO;
import com.example.krishivaanibackend.dto.LoginRequestDTO;
import com.example.krishivaanibackend.dto.RegisterRequestDTO;
import com.example.krishivaanibackend.entity.User;
import com.example.krishivaanibackend.repository.UserRepository;
import com.example.krishivaanibackend.service.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(locations = "classpath:application-test.properties")
class AuthJwtIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    private final ObjectMapper mapper = new ObjectMapper();

    @MockitoBean private VectorStore vectorStore;

    @Test
    void registerLoginDuplicateAndRoleBasedAccessControl() throws Exception {
        String userEmail = "farmer-" + System.currentTimeMillis() + "@test.com";
        RegisterRequestDTO reg = new RegisterRequestDTO();
        reg.setName("Farmer Test");
        reg.setEmail(userEmail);
        reg.setPassword("Password123");

        String resJson = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(reg)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        String userToken = mapper.readTree(resJson).get("token").asText();

        // Duplicate registration returns 400 with message
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(reg)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email already registered"));

        // Unauthenticated call returns 401 JSON body
        mockMvc.perform(get("/api/v1/questions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        // Tampered JWT returns 401
        mockMvc.perform(get("/api/v1/questions")
                        .header("Authorization", "Bearer " + userToken + "tampered"))
                .andExpect(status().isUnauthorized());

        // Valid USER token accesses /api/v1/questions
        mockMvc.perform(get("/api/v1/questions")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());

        // USER role cannot upload documents (403 Forbidden)
        DocumentUploadRequestDTO docReq = new DocumentUploadRequestDTO("Title", "Farming content body", "soil-health", "ICAR");
        mockMvc.perform(post("/api/v1/documents/upload")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(docReq)))
                .andExpect(status().isForbidden());

        // ADMIN role can upload documents (201 Created)
        String adminEmail = "admin-" + System.currentTimeMillis() + "@test.com";
        User admin = new User();
        admin.setName("Admin User");
        admin.setEmail(adminEmail);
        admin.setPassword(passwordEncoder.encode("AdminPass123"));
        admin.setRole("ADMIN");
        userRepository.save(admin);

        LoginRequestDTO loginReq = new LoginRequestDTO();
        loginReq.setEmail(adminEmail);
        loginReq.setPassword("AdminPass123");
        String adminRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(loginReq)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String adminToken = mapper.readTree(adminRes).get("token").asText();

        mockMvc.perform(post("/api/v1/documents/upload")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(docReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void invalidLoginCredentialsAndOrphanTokenAndBadInputReturnClean4xx() throws Exception {
        // 1. Unknown user login returns 401 (never 500)
        LoginRequestDTO unknownLogin = new LoginRequestDTO();
        unknownLogin.setEmail("nobody-" + System.currentTimeMillis() + "@test.com");
        unknownLogin.setPassword("WrongPass123");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(unknownLogin)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // 2. Wrong password for existing user returns 401
        String email = "pwtest-" + System.currentTimeMillis() + "@test.com";
        RegisterRequestDTO reg = new RegisterRequestDTO();
        reg.setName("PW Test");
        reg.setEmail(email);
        reg.setPassword("CorrectPass123");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(reg)))
                .andExpect(status().isOk());

        LoginRequestDTO wrongPw = new LoginRequestDTO();
        wrongPw.setEmail(email);
        wrongPw.setPassword("WrongPass999");
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(wrongPw)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // 3. Valid-signature JWT for a non-existent user returns 401 (not 500)
        String orphanJwt = jwtService.generateToken("deleted-user@test.com");
        mockMvc.perform(get("/api/v1/questions")
                        .header("Authorization", "Bearer " + orphanJwt))
                .andExpect(status().isUnauthorized());

        // 4. Malformed JSON returns 400
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        // 5. Missing required query parameter returns 400
        mockMvc.perform(get("/api/v1/knowledge/search"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
