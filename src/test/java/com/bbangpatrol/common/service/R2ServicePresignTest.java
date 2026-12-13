package com.bbangpatrol.common.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 서명은 네트워크 없이 로컬에서 만들어지므로 실제 S3Presigner 로 결과 URL 을 확인한다.
 * 공개 버킷이 아니라 비공개 버킷을 가리키는지, 만료 시간이 붙는지가 핵심이다.
 */
class R2ServicePresignTest {

    private final S3Presigner presigner = S3Presigner.builder()
            .endpointOverride(URI.create("https://account.r2.cloudflarestorage.com"))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("ak", "sk")))
            .region(Region.of("auto"))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build();

    private final R2Service r2Service = new R2Service(mock(S3Client.class), presigner);

    R2ServicePresignTest() {
        ReflectionTestUtils.setField(r2Service, "bucketName", "public-bucket");
        ReflectionTestUtils.setField(r2Service, "privateBucketName", "private-bucket");
        ReflectionTestUtils.setField(r2Service, "publicBaseUrl", "https://cdn.test");
    }

    @AfterEach
    void close() {
        presigner.close();
    }

    @Test
    @DisplayName("서명 URL 은 비공개 버킷을 가리키고 만료 시간과 서명이 붙는다")
    void 서명_URL_은_비공개_버킷과_만료를_담는다() {
        String url = r2Service.getPresignedUrl("preview/preview_receipt.jpg", Duration.ofMinutes(10));

        assertThat(url)
                .startsWith("https://account.r2.cloudflarestorage.com/private-bucket/preview/preview_receipt.jpg?")
                .contains("X-Amz-Expires=600")
                .contains("X-Amz-Signature=")
                .doesNotContain("cdn.test");
    }

    @Test
    @DisplayName("키가 비어 있으면 서명하지 않고 null 을 준다")
    void 빈_키는_null() {
        assertThat(r2Service.getPresignedUrl(null, Duration.ofMinutes(10))).isNull();
        assertThat(r2Service.getPresignedUrl(" ", Duration.ofMinutes(10))).isNull();
    }
}
