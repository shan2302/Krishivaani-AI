package com.example.krishivaanibackend.service;

import com.example.krishivaanibackend.dto.AuthResponseDTO;
import com.example.krishivaanibackend.dto.LoginRequestDTO;
import com.example.krishivaanibackend.dto.RegisterRequestDTO;
import com.example.krishivaanibackend.entity.User;
import com.example.krishivaanibackend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private JwtService jwtService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthenticationManager authenticationManager;

    @InjectMocks
    private AuthService authService;

    @Test
    void register_newEmail_savesUserAndReturnsJwt() {
        RegisterRequestDTO req = new RegisterRequestDTO();
        req.setName("Shantanu");
        req.setEmail("shan@kv.in");
        req.setPassword("Password123");

        when(userRepository.existsByEmail("shan@kv.in")).thenReturn(false);
        when(passwordEncoder.encode("Password123")).thenReturn("hashed");
        when(jwtService.generateToken("shan@kv.in")).thenReturn("jwt-token");

        AuthResponseDTO res = authService.register(req);

        assertThat(res.getToken()).isEqualTo("jwt-token");
        assertThat(res.getEmail()).isEqualTo("shan@kv.in");
        verify(userRepository).save(any(User.class));
    }

    @Test
    void register_duplicateEmail_throwsIllegalArgumentException() {
        RegisterRequestDTO req = new RegisterRequestDTO();
        req.setEmail("dup@kv.in");
        when(userRepository.existsByEmail("dup@kv.in")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> authService.register(req));
        verify(userRepository, never()).save(any());
    }

    @Test
    void login_validUser_authenticatesAndReturnsJwt() {
        LoginRequestDTO req = new LoginRequestDTO();
        req.setEmail("shan@kv.in");
        req.setPassword("Password123");

        User user = new User();
        user.setName("Shantanu");
        user.setEmail("shan@kv.in");

        when(userRepository.findByEmail("shan@kv.in")).thenReturn(Optional.of(user));
        when(jwtService.generateToken("shan@kv.in")).thenReturn("login-jwt");

        AuthResponseDTO res = authService.login(req);

        assertThat(res.getToken()).isEqualTo("login-jwt");
        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
    }

    @Test
    void login_missingUser_throwsIllegalArgumentException() {
        LoginRequestDTO req = new LoginRequestDTO();
        req.setEmail("missing@kv.in");
        req.setPassword("Password123");
        when(userRepository.findByEmail("missing@kv.in")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> authService.login(req));
    }
}
