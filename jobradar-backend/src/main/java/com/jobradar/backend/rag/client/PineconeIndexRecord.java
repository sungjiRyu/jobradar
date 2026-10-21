package com.jobradar.backend.rag.client;

import java.util.List;

public record PineconeIndexRecord(
        String id,
        String text,
        long jobId,
        String title,
        String company,
        String location,
        String jobType,
        String sourceUrl,
        List<String> techStacks,
        int chunkIndex,
        int chunkCount,
        String contentType,
        String contentHash
) {
}
