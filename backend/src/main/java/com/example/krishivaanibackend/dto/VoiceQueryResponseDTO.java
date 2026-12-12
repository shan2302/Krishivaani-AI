package com.example.krishivaanibackend.dto;

import java.util.List;

public class VoiceQueryResponseDTO {

    private Long questionId;
    private String transcription;
    private String language;
    private String answer;
    private List<SourceCitationDTO> sources = List.of();
    private String audioBase64;
    private String audioContentType;
    private String ttsEngine;
    private String ttsStatus;

    public VoiceQueryResponseDTO() {}

    public Long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
    }

    public String getTranscription() {
        return transcription;
    }

    public void setTranscription(String transcription) {
        this.transcription = transcription;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public List<SourceCitationDTO> getSources() {
        return sources;
    }

    public void setSources(List<SourceCitationDTO> sources) {
        this.sources = sources != null ? sources : List.of();
    }

    public String getAudioBase64() {
        return audioBase64;
    }

    public void setAudioBase64(String audioBase64) {
        this.audioBase64 = audioBase64;
    }

    public String getAudioContentType() {
        return audioContentType;
    }

    public void setAudioContentType(String audioContentType) {
        this.audioContentType = audioContentType;
    }

    public String getTtsEngine() {
        return ttsEngine;
    }

    public void setTtsEngine(String ttsEngine) {
        this.ttsEngine = ttsEngine;
    }

    public String getTtsStatus() {
        return ttsStatus;
    }

    public void setTtsStatus(String ttsStatus) {
        this.ttsStatus = ttsStatus;
    }
}
