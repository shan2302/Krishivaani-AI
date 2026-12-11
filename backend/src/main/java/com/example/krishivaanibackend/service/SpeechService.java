package com.example.krishivaanibackend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@Service
public class SpeechService {
    private final RestClient restClient;
    private final String groqApiKey;

    public SpeechService(@Value("${spring.ai.openai.api-key:}") String groqApiKey) {
        this.groqApiKey = groqApiKey;
        this.restClient = RestClient.builder()
                .baseUrl("https://api.groq.com/openai/v1")
                .build();
    }
    public String transcribe(MultipartFile audioFile, String language) {
        try {
            ByteArrayResource fileResource = new ByteArrayResource(audioFile.getBytes()) {
                @Override
                public String getFilename() {
                    return audioFile.getOriginalFilename() != null ? audioFile.getOriginalFilename() : "audio.webm";
                }
            };

            MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
            body.add("file", fileResource);
            body.add("model", "whisper-large-v3-turbo");
            if (language != null && !language.isBlank()) {
                body.add("language", language);
            }

            Map<?, ?> response = restClient.post()
                    .uri("/audio/transcriptions")
                    .header("Authorization", "Bearer " + groqApiKey)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            return response != null && response.get("text") != null
                    ? String.valueOf(response.get("text")).trim()
                    : "";
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read uploaded audio file", e);
        }
    }


}
