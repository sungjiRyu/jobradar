package com.jobradar.backend.rag.search;

import com.jobradar.backend.job.entity.Job;
import com.jobradar.backend.job.repository.JobRepository;
import com.jobradar.backend.rag.client.PineconeClient;
import com.jobradar.backend.rag.client.PineconeSearchHit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RagSearchService {

    private static final int PINECONE_TOP_K = 12;
    private static final int MAX_SOURCES = 5;

    private final PineconeClient pineconeClient;
    private final JobRepository jobRepository;

    @Transactional(readOnly = true)
    public List<RetrievedJob> search(String query) {
        List<PineconeSearchHit> hits = pineconeClient.search(query, PINECONE_TOP_K);
        if (hits.isEmpty()) {
            return List.of();
        }

        List<Long> jobIds = hits.stream()
                .map(PineconeSearchHit::jobId)
                .distinct()
                .toList();
        Map<Long, Job> activeJobs = new LinkedHashMap<>();
        for (Job job : jobRepository.findAllByIdInAndStatus(jobIds, Job.JobStatus.ACTIVE)) {
            activeJobs.put(job.getId(), job);
        }

        return hits.stream()
                .filter(hit -> activeJobs.containsKey(hit.jobId()))
                .filter(distinctByJobId())
                .limit(MAX_SOURCES)
                .map(hit -> toRetrievedJob(activeJobs.get(hit.jobId()), hit))
                .toList();
    }

    private java.util.function.Predicate<PineconeSearchHit> distinctByJobId() {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        return hit -> seen.add(hit.jobId());
    }

    private RetrievedJob toRetrievedJob(Job job, PineconeSearchHit hit) {
        return new RetrievedJob(
                job.getId(),
                job.getTitle(),
                job.getCompany(),
                job.getLocation(),
                job.getSourceUrl(),
                hit.text(),
                hit.score()
        );
    }
}
