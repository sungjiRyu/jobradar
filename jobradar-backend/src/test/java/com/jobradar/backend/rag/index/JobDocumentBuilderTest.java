package com.jobradar.backend.rag.index;

import com.jobradar.backend.job.entity.Job;
import com.jobradar.backend.job.entity.TechStack;
import com.jobradar.backend.rag.client.PineconeIndexRecord;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class JobDocumentBuilderTest {

    private final JobDocumentBuilder documentBuilder = new JobDocumentBuilder();

    @Test
    @DisplayName("제목과 목록 메타데이터를 정규화해 결정적인 검색 문서를 만든다")
    void build_normalizesListMetadata() {
        Job job = createJob(" 상세 내용은 포함되면 안 됩니다 ");
        job.getTechStacks().add(TechStack.builder().name(" Spring   Boot ").build());
        job.getTechStacks().add(TechStack.builder().name("Java").build());

        PineconeIndexRecord record = documentBuilder.build(job);

        assertThat(record.id()).isEqualTo("job-7-chunk-0");
        assertThat(record.text()).isEqualTo("""
                공고 제목: 신입 Java 백엔드 개발자
                회사: Job Radar
                지역: 서울
                경력: 신입
                고용 형태: 정규직
                직무: 백엔드
                기술 스택: Java, Spring Boot""");
        assertThat(record.text()).doesNotContain("상세 내용");
        assertThat(record.contentHash()).hasSize(64);
        assertThat(record.chunkIndex()).isZero();
        assertThat(record.chunkCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("상세 내용만 달라지면 검색 문서와 해시는 변하지 않는다")
    void build_ignoresDescriptionChanges() {
        PineconeIndexRecord first = documentBuilder.build(createJob("첫 번째 상세 내용"));
        PineconeIndexRecord second = documentBuilder.build(createJob("완전히 다른 상세 내용"));

        assertThat(second.text()).isEqualTo(first.text());
        assertThat(second.contentHash()).isEqualTo(first.contentHash());
        assertThat(second.id()).isEqualTo(first.id());
    }

    private Job createJob(String description) {
        Job job = Job.builder()
                .company(" Job   Radar ")
                .title(" 신입   Java 백엔드 개발자 ")
                .description(description)
                .location(" 서울 ")
                .experienceLevel(" 신입 ")
                .employmentType(" 정규직 ")
                .jobType(" 백엔드 ")
                .sourceUrl("https://example.com/jobs/7")
                .sourceSite("테스트")
                .build();
        ReflectionTestUtils.setField(job, "id", 7L);
        return job;
    }
}
