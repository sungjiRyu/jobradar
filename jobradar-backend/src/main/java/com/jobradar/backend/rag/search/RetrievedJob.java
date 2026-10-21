package com.jobradar.backend.rag.search;

public record RetrievedJob(
        long jobId,
        String title,
        String company,
        String location,
        String sourceUrl,
        String documentText,
        double score
) {
}
