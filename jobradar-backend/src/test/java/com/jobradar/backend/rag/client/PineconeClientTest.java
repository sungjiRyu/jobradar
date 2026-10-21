package com.jobradar.backend.rag.client;

import com.jobradar.backend.global.config.LocalEnvReader;
import com.jobradar.backend.global.exception.CustomException;
import com.jobradar.backend.global.exception.ErrorCode;
import com.jobradar.backend.rag.config.PineconeProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PineconeClientTest {

    private MockRestServiceServer server;
    private PineconeClient pineconeClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        PineconeProperties properties = new PineconeProperties(
                "test-key",
                "https://index.example.com",
                "jobradar-jobs",
                "job-posts",
                "2025-10",
                new LocalEnvReader()
        );
        pineconeClient = new PineconeClient(builder, new ObjectMapper(), properties);
    }

    @Test
    @DisplayName("텍스트 검색 응답을 공고 검색 결과로 변환한다")
    void search_mapsIntegratedEmbeddingResponse() {
        server.expect(requestTo("https://index.example.com/records/namespaces/job-posts/search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Api-Key", "test-key"))
                .andExpect(header("X-Pinecone-Api-Version", "2025-10"))
                .andRespond(withSuccess("""
                        {
                          "result": {
                            "hits": [{
                              "_id": "job-3-chunk-0",
                              "_score": 0.91,
                              "fields": {
                                "jobId": 3,
                                "text": "공고 제목: Java 백엔드"
                              }
                            }]
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        List<PineconeSearchHit> hits = pineconeClient.search("Java 공고", 12);

        assertThat(hits).containsExactly(new PineconeSearchHit(
                "job-3-chunk-0", 3L, 0.91, "공고 제목: Java 백엔드"
        ));
        server.verify();
    }

    @Test
    @DisplayName("공고 문서를 NDJSON 텍스트 레코드로 upsert한다")
    void upsert_sendsNdjsonRecords() {
        server.expect(requestTo("https://index.example.com/records/namespaces/job-posts/upsert"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.parseMediaType("application/x-ndjson")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"_id\":\"job-3-chunk-0\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"jobId\":3")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("공고 제목: Java 백엔드")))
                .andRespond(withSuccess());

        pineconeClient.upsert(List.of(new PineconeIndexRecord(
                "job-3-chunk-0",
                "공고 제목: Java 백엔드",
                3L,
                "Java 백엔드",
                "JobRadar",
                "서울",
                "백엔드",
                "https://example.com/jobs/3",
                List.of("Java"),
                0,
                1,
                "LIST_METADATA",
                "hash"
        )));

        server.verify();
    }

    @Test
    @DisplayName("Pinecone 5xx 응답을 챗봇 503 공통 예외로 변환한다")
    void search_serverError_throwsUnavailable() {
        server.expect(requestTo("https://index.example.com/records/namespaces/job-posts/search"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> pineconeClient.search("Java 공고", 12))
                .isInstanceOf(CustomException.class)
                .satisfies(error -> assertThat(((CustomException) error).getErrorCode())
                        .isEqualTo(ErrorCode.CHAT_SERVICE_UNAVAILABLE));
        server.verify();
    }

    @Test
    @DisplayName("기존 레코드의 콘텐츠 해시를 조회한다")
    void fetchContentHashes_readsMetadata() {
        server.expect(requestTo(
                        "https://index.example.com/vectors/fetch?ids=job-3-chunk-0&namespace=job-posts"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "vectors": {
                            "job-3-chunk-0": {
                              "id": "job-3-chunk-0",
                              "metadata": {"contentHash": "abc123"}
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        Map<String, String> hashes = pineconeClient.fetchContentHashes(List.of("job-3-chunk-0"));

        assertThat(hashes).containsEntry("job-3-chunk-0", "abc123");
        server.verify();
    }

    @Test
    @DisplayName("페이지를 따라 namespace의 JobRadar 레코드 ID를 모두 조회한다")
    void listRecordIds_followsPagination() {
        server.expect(requestTo(
                        "https://index.example.com/vectors/list?namespace=job-posts&prefix=job-&limit=100"))
                .andRespond(withSuccess("""
                        {
                          "vectors": [{"id": "job-1-chunk-0"}],
                          "pagination": {"next": "next-token"}
                        }
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(
                        "https://index.example.com/vectors/list?namespace=job-posts&prefix=job-&limit=100&paginationToken=next-token"))
                .andRespond(withSuccess("""
                        {"vectors": [{"id": "job-2-chunk-0"}]}
                        """, MediaType.APPLICATION_JSON));

        Set<String> ids = pineconeClient.listRecordIds();

        assertThat(ids).containsExactly("job-1-chunk-0", "job-2-chunk-0");
        server.verify();
    }

    @Test
    @DisplayName("마감 공고 레코드를 지정한 namespace에서 삭제한다")
    void delete_sendsIdsAndNamespace() {
        server.expect(requestTo("https://index.example.com/vectors/delete"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"ids":["job-2-chunk-0"],"namespace":"job-posts"}
                        """))
                .andRespond(withSuccess());

        pineconeClient.delete(List.of("job-2-chunk-0"));

        server.verify();
    }
}
