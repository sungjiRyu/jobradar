package com.jobradar.backend.rag.index;

import com.jobradar.backend.job.entity.Job;
import com.jobradar.backend.job.repository.JobRepository;
import com.jobradar.backend.rag.client.PineconeIndexRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class JobIndexDocumentReader {

    private final JobRepository jobRepository;
    private final JobDocumentBuilder documentBuilder;

    @Transactional(readOnly = true)
    public Page<PineconeIndexRecord> readActivePage(Pageable pageable) {
        return jobRepository.findByStatusOrderByIdAsc(Job.JobStatus.ACTIVE, pageable)
                .map(documentBuilder::build);
    }

    @Transactional(readOnly = true)
    public Page<PineconeIndexRecord> readLatestActivePage(Pageable pageable) {
        return jobRepository.findByStatusOrderByIdDesc(Job.JobStatus.ACTIVE, pageable)
                .map(documentBuilder::build);
    }

    @Transactional(readOnly = true)
    public List<Long> readActiveIds() {
        return jobRepository.findIdsByStatus(Job.JobStatus.ACTIVE);
    }
}
