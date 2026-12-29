package com.anush.hamrospace.question.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QuestionUpdateRequest(
        @NotBlank(message = "Question text is required")
        @Size(min = 10, max = 1000, message = "Question must be between 10 and 1000 characters")
        String questionText) {
}
