package com.jobradar.backend.chat.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChatRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    @DisplayName("질문 앞뒤 공백을 제거한 뒤 최소 길이를 검증한다")
    void validation_usesTrimmedMessage() {
        ChatRequest request = new ChatRequest("  한  ");

        assertThat(request.message()).isEqualTo("한");
        assertThat(validator.validate(request)).hasSize(1);
    }

    @Test
    @DisplayName("2자 이상 500자 이하 질문을 허용한다")
    void validation_acceptsAllowedLength() {
        assertThat(validator.validate(new ChatRequest("공고"))).isEmpty();
        assertThat(validator.validate(new ChatRequest("가".repeat(500)))).isEmpty();
        assertThat(validator.validate(new ChatRequest("가".repeat(501)))).hasSize(1);
    }
}
