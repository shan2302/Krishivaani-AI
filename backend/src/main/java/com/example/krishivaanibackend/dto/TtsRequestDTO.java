package com.example.krishivaanibackend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class TtsRequestDTO {

    @NotBlank(message = "Text for speech synthesis cannot be blank")
    @Size(min = 1, max = 3000, message = "Text for speech synthesis must not exceed 3000 characters")
    private String text;

    @Pattern(regexp = "^(en|hi|kn)$", message = "Language must be one of: en, hi, kn")
    private String language = "en";

    public TtsRequestDTO() {}

    public TtsRequestDTO(String text, String language) {
        this.text = text;
        this.language = language;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }
}
