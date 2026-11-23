package com.g01.club.config;

import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MinIO 客户端配置。
 *
 * <p>endpoint 支持带 scheme（http/https）；生产环境通过环境变量注入，不写死凭据。
 */
@Configuration
public class MinioConfig {

    @Bean
    public MinioClient minioClient(
            @Value("${g01.storage.minio.endpoint:http://127.0.0.1:9000}") String endpoint,
            @Value("${g01.storage.minio.access-key:minioadmin}") String accessKey,
            @Value("${g01.storage.minio.secret-key:minioadmin}") String secretKey) {
        if (endpoint == null || endpoint.isBlank()) {
            throw new IllegalStateException("MinIO endpoint 未配置：请设置 MINIO_ENDPOINT");
        }
        if (accessKey == null || accessKey.isBlank() || secretKey == null || secretKey.isBlank()) {
            throw new IllegalStateException("MinIO 凭据未配置：请设置 MINIO_ACCESS_KEY / MINIO_SECRET_KEY");
        }
        return MinioClient.builder()
                .endpoint(endpoint.trim())
                .credentials(accessKey, secretKey)
                .build();
    }
}
