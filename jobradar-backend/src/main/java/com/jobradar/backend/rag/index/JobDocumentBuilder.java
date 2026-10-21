package com.jobradar.backend.rag.index;

import com.jobradar.backend.job.entity.Job;
import com.jobradar.backend.job.entity.TechStack;
import com.jobradar.backend.rag.client.PineconeIndexRecord;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

@Component
public class JobDocumentBuilder {

    private static final String CONTENT_TYPE = "LIST_METADATA";

    public PineconeIndexRecord build(Job job) {
        List<String> techStacks = job.getTechStacks().stream()
                .map(TechStack::getName)
                .map(this::normalize)
                .filter(value -> !value.isBlank())
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();

        List<String> lines = new ArrayList<>();
        addLine(lines, "공고 제목", job.getTitle());
        addLine(lines, "회사", job.getCompany());
        addLine(lines, "지역", job.getLocation());
        addLine(lines, "경력", job.getExperienceLevel());
        addLine(lines, "고용 형태", job.getEmploymentType());
        addLine(lines, "직무", job.getJobType());
        if (!techStacks.isEmpty()) {
            lines.add("기술 스택: " + String.join(", ", techStacks));
        }

        String text = String.join("\n", lines);
        return new PineconeIndexRecord(
                recordId(job.getId()),
                text,
                job.getId(),
                normalize(job.getTitle()),
                normalize(job.getCompany()),
                normalize(job.getLocation()),
                nullableNormalized(job.getJobType()),
                normalize(job.getSourceUrl()),
                techStacks,
                0,
                1,
                CONTENT_TYPE,
                sha256(text)
        );
    }

    public String recordId(long jobId) {
        return "job-" + jobId + "-chunk-0";
    }

    private void addLine(List<String> lines, String label, String value) {
        String normalized = nullableNormalized(value);
        if (normalized != null) {
            lines.add(label + ": " + normalized);
        }
    }

    private String nullableNormalized(String value) {
        if (value == null) {
            return null;
        }
        String normalized = normalize(value);
        return normalized.isBlank() ? null : normalized;
    }

    private String normalize(String value) {
        return value == null ? "" : value.strip().replaceAll("\\s+", " ");
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", e);
        }
    }
}
