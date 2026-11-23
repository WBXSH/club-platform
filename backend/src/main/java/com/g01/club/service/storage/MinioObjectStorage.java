package com.g01.club.service.storage;

import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.InputStream;

/**
 * MinIO 对象存储实现。
 *
 * <p>启动时确保 bucket 存在；MinIO 可能比应用晚就绪（compose 同时启动），
 * 因此初始化带 15 次、每次 2 秒的等待重试，避免容器启动顺序导致应用直接退出。
 *
 * <p>对象不存在统一转成 {@link StorageNotFoundException}，由业务层映射为 40400；
 * 网络/鉴权/bucket 异常转成 {@link StorageException}，由业务层映射为 50000。
 */
@Component
@Slf4j
public class MinioObjectStorage implements ObjectStorage {

    private static final int INIT_MAX_ATTEMPTS = 15;
    private static final long INIT_RETRY_MILLIS = 2000L;

    private final MinioClient client;
    private final String bucket;

    public MinioObjectStorage(MinioClient client,
                              @Value("${g01.storage.minio.bucket:g01-receipts}") String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    @PostConstruct
    public void init() {
        for (int attempt = 1; attempt <= INIT_MAX_ATTEMPTS; attempt++) {
            try {
                boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
                if (!exists) {
                    client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                    log.info("MinIO bucket 已创建 bucket={}", bucket);
                }
                log.info("MinIO 初始化完成 endpoint={} bucket={}", description(), bucket);
                return;
            } catch (Exception ex) {
                if (attempt == INIT_MAX_ATTEMPTS) {
                    throw new IllegalStateException(
                            "MinIO 初始化失败（bucket=" + bucket + "）：请检查 MINIO_ENDPOINT / 凭据 / 服务状态", ex);
                }
                log.warn("MinIO 尚未就绪（{}/{}）：{}", attempt, INIT_MAX_ATTEMPTS, ex.getMessage());
                try {
                    Thread.sleep(INIT_RETRY_MILLIS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("MinIO 初始化等待被中断", interrupted);
                }
            }
        }
    }

    @Override
    public void put(String key, InputStream content, long size, String contentType) {
        try {
            client.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(key)
                    .stream(content, size, -1)
                    .contentType(contentType)
                    .build());
        } catch (Exception ex) {
            throw new StorageException("写入 MinIO 失败 key=" + key, ex);
        }
    }

    @Override
    public InputStream get(String key) {
        try {
            return client.getObject(GetObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (ErrorResponseException ex) {
            if (isNotFound(ex)) {
                throw new StorageNotFoundException("对象不存在 key=" + key, ex);
            }
            throw new StorageException("读取 MinIO 失败 key=" + key, ex);
        } catch (Exception ex) {
            throw new StorageException("读取 MinIO 失败 key=" + key, ex);
        }
    }

    @Override
    public boolean exists(String key) {
        try {
            client.statObject(StatObjectArgs.builder().bucket(bucket).object(key).build());
            return true;
        } catch (ErrorResponseException ex) {
            if (isNotFound(ex)) {
                return false;
            }
            throw new StorageException("检查 MinIO 对象失败 key=" + key, ex);
        } catch (Exception ex) {
            throw new StorageException("检查 MinIO 对象失败 key=" + key, ex);
        }
    }

    @Override
    public void remove(String key) {
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (Exception ex) {
            throw new StorageException("删除 MinIO 对象失败 key=" + key, ex);
        }
    }

    @Override
    public String description() {
        return "minio://" + bucket;
    }

    private boolean isNotFound(ErrorResponseException ex) {
        String code = ex.errorResponse() == null ? null : ex.errorResponse().code();
        return "NoSuchKey".equals(code) || "NoSuchObject".equals(code) || "NoSuchBucket".equals(code);
    }
}
