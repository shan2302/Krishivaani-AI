package com.example.krishivaanibackend.Controller;

import com.example.krishivaanibackend.config.JwtAuthenicationFilter;
import com.example.krishivaanibackend.exception.GlobalExceptionHandler;
import com.example.krishivaanibackend.service.JwtService;
import com.example.krishivaanibackend.service.SpeechService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(VoiceController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class VoiceControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private SpeechService speechService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private JwtAuthenicationFilter jwtAuthenicationFilter;

    @Test
    void transcribe_validAudio_returnsTranscription() throws Exception {
        MockMultipartFile audio = new MockMultipartFile("audio", "query.wav", "audio/wav", "RIFFDATA".getBytes());
        when(speechService.transcribe(any(), eq("hi"))).thenReturn("गेहूं की सिंचाई कब करें?");

        mockMvc.perform(multipart("/api/v1/voice/transcribe").file(audio).param("language", "hi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transcription").value("गेहूं की सिंचाई कब करें?"))
                .andExpect(jsonPath("$.language").value("hi"))
                .andExpect(jsonPath("$.status").value("Success"));
    }

    @Test
    void transcribe_emptyAudio_returns400() throws Exception {
        MockMultipartFile empty = new MockMultipartFile("audio", "empty.wav", "audio/wav", new byte[0]);

        mockMvc.perform(multipart("/api/v1/voice/transcribe").file(empty).param("language", "en"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
