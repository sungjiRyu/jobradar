package com.jobradar.backend.rag.controller;

import com.jobradar.backend.global.common.ApiResponse;
import com.jobradar.backend.rag.index.JobIndexingJobRunner;
import com.jobradar.backend.rag.index.JobIndexingResult;
import com.jobradar.backend.rag.index.JobIndexingService;
import com.jobradar.backend.rag.index.RagSearchEvaluationResponse;
import com.jobradar.backend.rag.search.RagSearchService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/admin/rag")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class RagAdminController {

    private final JobIndexingJobRunner jobRunner;
    private final JobIndexingService jobIndexingService;
    private final RagSearchService ragSearchService;

    @PostMapping("/index/sample")
    public ResponseEntity<ApiResponse<JobIndexingResult>> indexSample(
            @RequestParam(defaultValue = "50") @Min(1) @Max(96) int limit
    ) {
        return ResponseEntity.ok(ApiResponse.ok(jobIndexingService.indexSample(limit)));
    }

    @PostMapping("/index/rebuild")
    public ResponseEntity<String> rebuildAll() {
        jobRunner.rebuildAllAsync();
        return ResponseEntity.accepted().body("RAG 전체 인덱싱이 백그라운드에서 시작되었습니다.");
    }

    @PostMapping("/index/sync")
    public ResponseEntity<String> synchronize() {
        jobRunner.synchronizeAsync();
        return ResponseEntity.accepted().body("RAG 증분 인덱싱이 백그라운드에서 시작되었습니다.");
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<RagSearchEvaluationResponse>>> evaluateSearch(
            @RequestParam @Size(min = 2, max = 500) String query
    ) {
        List<RagSearchEvaluationResponse> results = ragSearchService.search(query.strip()).stream()
                .map(RagSearchEvaluationResponse::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(results));
    }
}
