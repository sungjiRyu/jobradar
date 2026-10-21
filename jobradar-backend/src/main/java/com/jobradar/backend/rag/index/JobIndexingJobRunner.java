package com.jobradar.backend.rag.index;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class JobIndexingJobRunner {

    private final JobIndexingService jobIndexingService;

    @Async
    public void rebuildAllAsync() {
        try {
            jobIndexingService.rebuildAll();
        } catch (Exception e) {
            log.error("[RAG] 전체 인덱싱 실패", e);
        }
    }

    @Async
    public void synchronizeAsync() {
        try {
            jobIndexingService.synchronize();
        } catch (Exception e) {
            log.error("[RAG] 증분 인덱싱 실패", e);
        }
    }
}
