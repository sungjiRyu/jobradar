package com.jobradar.backend.rag.index;

import com.jobradar.backend.global.config.LocalEnvReader;
import com.jobradar.backend.global.lock.RedisLockExecutor;
import com.jobradar.backend.rag.client.PineconeClient;
import com.jobradar.backend.rag.client.PineconeIndexRecord;
import com.jobradar.backend.rag.config.PineconeProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class JobIndexingServiceTest {

    @Mock
    private JobIndexDocumentReader documentReader;

    @Mock
    private JobDocumentBuilder documentBuilder;

    @Mock
    private PineconeClient pineconeClient;

    private JobIndexingService indexingService;

    @BeforeEach
    void setUp() {
        PineconeProperties properties = new PineconeProperties(
                "test-key",
                "index.example.com",
                "jobradar-jobs",
                "job-posts",
                "2025-10",
                new LocalEnvReader()
        );
        indexingService = new JobIndexingService(
                documentReader,
                documentBuilder,
                pineconeClient,
                properties,
                new ImmediateRedisLockExecutor()
        );
    }

    @Test
    @DisplayName("콘텐츠 해시가 같은 공고는 증분 동기화에서 다시 upsert하지 않는다")
    void synchronize_skipsUnchangedRecord() {
        PineconeIndexRecord record = record(1L, "same-hash");
        given(documentReader.readActivePage(any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(record)));
        given(pineconeClient.fetchContentHashes(List.of(record.id())))
                .willReturn(Map.of(record.id(), "same-hash"));
        given(documentReader.readActiveIds()).willReturn(List.of(1L));
        given(documentBuilder.recordId(1L)).willReturn(record.id());
        given(pineconeClient.listRecordIds()).willReturn(Set.of(record.id()));

        JobIndexingResult result = indexingService.synchronize();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PineconeIndexRecord>> captor = ArgumentCaptor.forClass(List.class);
        verify(pineconeClient).upsert(captor.capture());
        assertThat(captor.getValue()).isEmpty();
        assertThat(result.upsertedCount()).isZero();
        assertThat(result.deletedCount()).isZero();
    }

    @Test
    @DisplayName("활성 공고에 없는 Pinecone 레코드는 삭제한다")
    void synchronize_deletesInactiveRecord() {
        given(documentReader.readActivePage(any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of()));
        given(documentReader.readActiveIds()).willReturn(List.of(1L));
        given(documentBuilder.recordId(1L)).willReturn("job-1-chunk-0");
        given(pineconeClient.listRecordIds()).willReturn(Set.of("job-1-chunk-0", "job-2-chunk-0"));

        JobIndexingResult result = indexingService.synchronize();

        verify(pineconeClient).delete(List.of("job-2-chunk-0"));
        assertThat(result.deletedCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("시험 인덱싱은 요청한 수의 최신 활성 공고만 upsert하고 삭제하지 않는다")
    void indexSample_upsertsLatestActiveRecordsWithoutDeleting() {
        PineconeIndexRecord first = record(2L, "hash-2");
        PineconeIndexRecord second = record(1L, "hash-1");
        given(documentReader.readLatestActivePage(any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(first, second)));

        JobIndexingResult result = indexingService.indexSample(2);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PineconeIndexRecord>> recordsCaptor =
                ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(documentReader).readLatestActivePage(pageableCaptor.capture());
        verify(pineconeClient).upsert(recordsCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(2);
        assertThat(recordsCaptor.getValue()).containsExactly(first, second);
        assertThat(result).isEqualTo(new JobIndexingResult(2, 2, 0));
        verify(pineconeClient, never()).listRecordIds();
        verify(pineconeClient, never()).delete(any());
    }

    private PineconeIndexRecord record(long jobId, String hash) {
        return new PineconeIndexRecord(
                "job-" + jobId + "-chunk-0",
                "공고 제목: Java 백엔드",
                jobId,
                "Java 백엔드",
                "JobRadar",
                "서울",
                "백엔드",
                "https://example.com/jobs/" + jobId,
                List.of("Java"),
                0,
                1,
                "LIST_METADATA",
                hash
        );
    }

    private static class ImmediateRedisLockExecutor extends RedisLockExecutor {

        ImmediateRedisLockExecutor() {
            super(null);
        }

        @Override
        public <T> T executeWithLock(
                String key,
                long waitTime,
                long leaseTime,
                TimeUnit timeUnit,
                Supplier<T> task
        ) {
            return task.get();
        }
    }
}
