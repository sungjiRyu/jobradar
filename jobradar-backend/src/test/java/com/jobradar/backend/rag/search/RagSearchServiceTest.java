package com.jobradar.backend.rag.search;

import com.jobradar.backend.job.entity.Job;
import com.jobradar.backend.job.repository.JobRepository;
import com.jobradar.backend.rag.client.PineconeClient;
import com.jobradar.backend.rag.client.PineconeSearchHit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class RagSearchServiceTest {

    @Mock
    private PineconeClient pineconeClient;

    @Mock
    private JobRepository jobRepository;

    private RagSearchService ragSearchService;

    @BeforeEach
    void setUp() {
        ragSearchService = new RagSearchService(pineconeClient, jobRepository);
    }

    @Test
    @DisplayName("Pinecone 결과 중 DB에서 활성 상태가 확인된 공고만 순서대로 반환한다")
    void search_revalidatesActiveJobs() {
        PineconeSearchHit first = new PineconeSearchHit("job-1-chunk-0", 1L, 0.91, "첫 공고 문서");
        PineconeSearchHit closed = new PineconeSearchHit("job-2-chunk-0", 2L, 0.89, "마감 공고 문서");
        PineconeSearchHit duplicate = new PineconeSearchHit("job-1-chunk-1", 1L, 0.80, "중복 조각");
        given(pineconeClient.search("Spring 신입", 12)).willReturn(List.of(first, closed, duplicate));

        Job activeJob = job(1L, "Spring 백엔드");
        given(jobRepository.findAllByIdInAndStatus(List.of(1L, 2L), Job.JobStatus.ACTIVE))
                .willReturn(List.of(activeJob));

        List<RetrievedJob> results = ragSearchService.search("Spring 신입");

        assertThat(results).hasSize(1);
        assertThat(results.getFirst().jobId()).isEqualTo(1L);
        assertThat(results.getFirst().score()).isEqualTo(0.91);
        assertThat(results.getFirst().documentText()).isEqualTo("첫 공고 문서");
    }

    private Job job(long id, String title) {
        Job job = Job.builder()
                .company("테스트 회사")
                .title(title)
                .location("서울")
                .sourceUrl("https://example.com/jobs/" + id)
                .sourceSite("테스트")
                .build();
        ReflectionTestUtils.setField(job, "id", id);
        return job;
    }
}
