package com.example.krishivaanibackend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private JwtService jwtService;
    private static final String TEST_SECRET = Base64.getEncoder()
            .encodeToString("01234567890123456789012345678901".getBytes());

    @BeforeEach
    void setUp() {
        jwtService = new JwtService();
        ReflectionTestUtils.setField(jwtService, "secret", TEST_SECRET);
        ReflectionTestUtils.setField(jwtService, "expirationMs", 60_000L);
    }

    @Test
    void generateAndValidateToken_succeedsForValidToken() {
        String token = jwtService.generateToken("shantanu@krishivaani.in");

        assertThat(jwtService.extractEmail(token)).isEqualTo("shantanu@krishivaani.in");
        assertTrue(jwtService.isTokenValid(token));
    }

    @Test
    void isTokenValid_returnsFalseForTamperedOrExpiredTokens() {
        String valid = jwtService.generateToken("shantanu@krishivaani.in");
        assertFalse(jwtService.isTokenValid(valid + "tampered"));
        assertFalse(jwtService.isTokenValid("not.a.jwt"));

        ReflectionTestUtils.setField(jwtService, "expirationMs", -5_000L);
        String expired = jwtService.generateToken("shantanu@krishivaani.in");
        assertFalse(jwtService.isTokenValid(expired));
    }
}
