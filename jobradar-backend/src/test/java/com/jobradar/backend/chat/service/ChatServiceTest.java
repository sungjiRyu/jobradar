package com.jobradar.backend.chat.service;

import com.jobradar.backend.chat.client.GroqChatClient;
import com.jobradar.backend.chat.dto.ChatResponse;
import com.jobradar.backend.rag.search.RagSearchService;
import com.jobradar.backend.rag.search.RetrievedJob;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private RagSearchService ragSearchService;

    @Mock
    private GroqChatClient groqChatClient;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatService(ragSearchService, groqChatClient);
    }

    @Test
    @DisplayName("검색 결과가 없으면 Groq를 호출하지 않는다")
    void chat_withoutResults_skipsGroq() {
        given(ragSearchService.search("없는 공고")).willReturn(List.of());

        ChatResponse response = chatService.chat("없는 공고");

        assertThat(response.sources()).isEmpty();
        assertThat(response.retrievedCount()).isZero();
        assertThat(response.answer()).contains("찾지 못했습니다");
        verify(groqChatClient, never()).complete(anyString(), anyString());
    }

    @Test
    @DisplayName("검색 문서와 질문을 Groq에 전달하고 출처를 함께 반환한다")
    void chat_withResults_returnsGroundedAnswerAndSources() {
        RetrievedJob job = new RetrievedJob(
                3L,
                "Java 백엔드",
                "JobRadar",
                "서울",
                "https://example.com/jobs/3",
                "공고 제목: Java 백엔드\n회사: JobRadar",
                0.88
        );
        given(ragSearchService.search("서울 Java 공고")).willReturn(List.of(job));
        given(groqChatClient.complete(anyString(), anyString())).willReturn("관련 공고입니다. [1]");

        ChatResponse response = chatService.chat("서울 Java 공고");

        assertThat(response.answer()).isEqualTo("관련 공고입니다. [1]");
        assertThat(response.sources()).hasSize(1);
        assertThat(response.sources().getFirst().jobId()).isEqualTo(3L);
        assertThat(response.retrievedCount()).isEqualTo(1);

        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(groqChatClient).complete(anyString(), userPrompt.capture());
        assertThat(userPrompt.getValue())
                .contains("서울 Java 공고")
                .contains("[1]")
                .contains("공고 제목: Java 백엔드");
    }
}
