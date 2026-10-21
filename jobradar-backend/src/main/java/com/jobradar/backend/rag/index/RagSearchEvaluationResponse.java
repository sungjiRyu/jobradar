package com.jobradar.backend.rag.index;

import com.jobradar.backend.rag.search.RetrievedJob;

public record RagSearchEvaluationResponse(
        long jobId,
        String title,
        String company,
        String location,
        double score
) {
    public static RagSearchEvaluationResponse from(RetrievedJob job) {
        return new RagSearchEvaluationResponse(
                job.jobId(), job.title(), job.company(), job.location(), job.score()
        );
    }
}
