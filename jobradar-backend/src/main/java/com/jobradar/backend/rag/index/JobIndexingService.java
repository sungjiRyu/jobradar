package com.jobradar.backend.rag.index;

import com.jobradar.backend.global.lock.RedisLockExecutor;
import com.jobradar.backend.rag.client.PineconeClient;
import com.jobradar.backend.rag.client.PineconeIndexRecord;
import com.jobradar.backend.rag.config.PineconeProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobIndexingService {

    private static final String LOCK_KEY = "rag:job-indexing";
    private static final int UPSERT_BATCH_SIZE = 96;
    private static final int DELETE_BATCH_SIZE = 1_000;

    private final JobIndexDocumentReader documentReader;
    private final JobDocumentBuilder documentBuilder;
    private final PineconeClient pineconeClient;
    private final PineconeProperties properties;
    private final RedisLockExecutor redisLockExecutor;

    public JobIndexingResult rebuildAll() {
        properties.requireConfigured();
        return withLock(() -> index(false));
    }

    public JobIndexingResult synchronize() {
        properties.requireConfigured();
        return withLock(() -> index(true));
    }

    public JobIndexingResult indexSample(int limit) {
        properties.requireConfigured();
        return withLock(() -> {
            List<PineconeIndexRecord> records = documentReader
                    .readLatestActivePage(PageRequest.of(0, limit))
                    .getContent();
            pineconeClient.upsert(records);
            log.info("[RAG] 시험 인덱싱 완료: examined={}, upserted={}",
                    records.size(), records.size());
            return new JobIndexingResult(records.size(), records.size(), 0);
        });
    }

    public void synchronizeIfConfigured() {
        if (!properties.isConfigured()) {
            log.info("[RAG] Pinecone 설정이 없어 증분 동기화를 건너뜁니다.");
            return;
        }
        synchronize();
    }

    private JobIndexingResult index(boolean onlyChanged) {
        int pageNumber = 0;
        int examinedCount = 0;
        int upsertedCount = 0;
        Page<PineconeIndexRecord> page;

        do {
            page = documentReader.readActivePage(PageRequest.of(pageNumber, UPSERT_BATCH_SIZE));
            List<PineconeIndexRecord> records = page.getContent();
            examinedCount += records.size();

            List<PineconeIndexRecord> upsertTargets = onlyChanged
                    ? changedRecords(records)
                    : records;
            pineconeClient.upsert(upsertTargets);
            upsertedCount += upsertTargets.size();
            pageNumber++;
        } while (page.hasNext());

        int deletedCount = deleteInactiveRecords();
        log.info("[RAG] 인덱싱 완료: examined={}, upserted={}, deleted={}",
                examinedCount, upsertedCount, deletedCount);
        return new JobIndexingResult(examinedCount, upsertedCount, deletedCount);
    }

    private List<PineconeIndexRecord> changedRecords(List<PineconeIndexRecord> records) {
        List<String> ids = records.stream().map(PineconeIndexRecord::id).toList();
        Map<String, String> existingHashes = pineconeClient.fetchContentHashes(ids);
        return records.stream()
                .filter(record -> !record.contentHash().equals(existingHashes.get(record.id())))
                .toList();
    }

    private int deleteInactiveRecords() {
        Set<String> activeRecordIds = new HashSet<>();
        for (Long jobId : documentReader.readActiveIds()) {
            activeRecordIds.add(documentBuilder.recordId(jobId));
        }

        List<String> staleIds = pineconeClient.listRecordIds().stream()
                .filter(id -> !activeRecordIds.contains(id))
                .toList();
        for (int start = 0; start < staleIds.size(); start += DELETE_BATCH_SIZE) {
            int end = Math.min(start + DELETE_BATCH_SIZE, staleIds.size());
            pineconeClient.delete(new ArrayList<>(staleIds.subList(start, end)));
        }
        return staleIds.size();
    }

    private JobIndexingResult withLock(java.util.function.Supplier<JobIndexingResult> task) {
        return redisLockExecutor.executeWithLock(
                LOCK_KEY,
                1,
                2,
                TimeUnit.HOURS,
                task
        );
    }
}
