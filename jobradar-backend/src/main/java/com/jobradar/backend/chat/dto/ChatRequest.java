package com.jobradar.backend.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @NotBlank(message = "질문을 입력해 주세요.")
        @Size(min = 2, max = 500, message = "질문은 2자 이상 500자 이하로 입력해 주세요.")
        String message
) {
    public ChatRequest {
        if (message != null) {
            message = message.strip();
        }
    }
}
