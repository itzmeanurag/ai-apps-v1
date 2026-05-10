package com.rag.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class FeedbackRequest {

    @NotBlank
    private String sessionId;

    @NotBlank
    private String question;

    @NotBlank
    private String answer;

    @Min(1) @Max(5)
    private int rating;

    private String comment;
}
