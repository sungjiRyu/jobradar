package com.jobradar.backend.rag.index;

public record JobIndexingResult(
        int examinedCount,
        int upsertedCount,
        int deletedCount
) {
}
