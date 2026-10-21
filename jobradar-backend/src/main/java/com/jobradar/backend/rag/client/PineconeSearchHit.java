package com.jobradar.backend.rag.client;

public record PineconeSearchHit(
        String id,
        long jobId,
        double score,
        String text
) {
}
