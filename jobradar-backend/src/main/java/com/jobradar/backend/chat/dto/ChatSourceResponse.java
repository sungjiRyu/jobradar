package com.jobradar.backend.chat.dto;

import com.jobradar.backend.rag.search.RetrievedJob;

public record ChatSourceResponse(
        long jobId,
        String title,
        String company,
        String location,
        String sourceUrl,
        double score
) {
    public static ChatSourceResponse from(RetrievedJob job) {
        return new ChatSourceResponse(
                job.jobId(),
                job.title(),
                job.company(),
                job.location(),
                job.sourceUrl(),
                job.score()
        );
    }
}
