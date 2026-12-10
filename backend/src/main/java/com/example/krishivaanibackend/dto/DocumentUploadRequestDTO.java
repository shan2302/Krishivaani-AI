package com.example.krishivaanibackend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class DocumentUploadRequestDTO {

    @NotBlank(message = "Title must not be blank")
    @Size(max=500,message = "Title must not exceed 500 characters")
    private String title;

    @NotBlank(message = "Content must not be blank")
    private String content;

    @Size(max = 100,message = "Category must not exceed 100 characters")
    private String category;  //e.g. "pest-control", "soil-health", "irrigation"

    @Size(max = 500,message = "Source must not exceed 500 characters")
    private String source;    //e.g. "FAO Report 2023", "https://www.agriculture.gov/soil-health"

    public DocumentUploadRequestDTO(){}

    public DocumentUploadRequestDTO(String title,String content, String category, String source){
        this.title=title;
        this.content = content;
        this.category=category;
        this.source = source;
    }

    // --- Getters and Setters ---
    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}