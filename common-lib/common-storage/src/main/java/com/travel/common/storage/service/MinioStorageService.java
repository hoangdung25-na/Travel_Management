package com.travel.common.storage.service;

import com.travel.common.storage.config.StorageProperties;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.SetBucketPolicyArgs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * MinIO / S3-compatible implementation of {@link StorageService}.
 * Auto-creates the target bucket with public-read policy on first upload.
 */
public class MinioStorageService implements StorageService {

    private static final Logger log = LoggerFactory.getLogger(MinioStorageService.class);
    private static final long PART_SIZE_BYTES = 5L * 1024 * 1024;

    private final MinioClient minioClient;
    private final StorageProperties properties;
    private final AtomicBoolean bucketReady = new AtomicBoolean(false);

    public MinioStorageService(StorageProperties properties) {
        this.properties = properties;
        this.minioClient = MinioClient.builder()
                .endpoint(properties.getEndpoint())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .build();
    }

    @Override
    public String uploadFile(String fileName, InputStream inputStream, String contentType) {
        ensureBucketExistsWithPublicRead();
        String normalizedName = fileName.startsWith("/") ? fileName.substring(1) : fileName;
        try {
            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(properties.getBucketName())
                            .object(normalizedName)
                            .stream(inputStream, -1, PART_SIZE_BYTES)
                            .contentType(contentType)
                            .build()
            );
            String baseUrl = properties.getPublicEndpoint();
            if (baseUrl.endsWith("/")) {
                baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
            }
            return baseUrl + "/" + properties.getBucketName() + "/" + normalizedName;
        } catch (Exception e) {
            log.error("Không thể tải tệp '{}' lên MinIO bucket '{}'", normalizedName, properties.getBucketName(), e);
            throw new RuntimeException("Không thể lưu tệp lên hệ thống lưu trữ", e);
        }
    }

    @Override
    public void deleteFile(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        String normalizedName = fileName.startsWith("/") ? fileName.substring(1) : fileName;
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(properties.getBucketName())
                            .object(normalizedName)
                            .build()
            );
        } catch (Exception e) {
            log.warn("Không thể xóa tệp '{}' khỏi MinIO bucket '{}': {}", normalizedName, properties.getBucketName(), e.getMessage());
        }
    }

    private void ensureBucketExistsWithPublicRead() {
        if (bucketReady.get()) {
            return;
        }
        synchronized (this) {
            if (bucketReady.get()) {
                return;
            }
            String bucket = properties.getBucketName();
            try {
                boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
                if (!exists) {
                    minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                    log.info("Đã tự động tạo MinIO bucket: {}", bucket);
                }
                String publicReadPolicy = """
                        {
                          "Version": "2012-10-17",
                          "Statement": [
                            {
                              "Effect": "Allow",
                              "Principal": {"AWS": ["*"]},
                              "Action": ["s3:GetObject"],
                              "Resource": ["arn:aws:s3:::%s/*"]
                            }
                          ]
                        }
                        """.formatted(bucket);
                minioClient.setBucketPolicy(
                        SetBucketPolicyArgs.builder()
                                .bucket(bucket)
                                .config(publicReadPolicy)
                                .build()
                );
                bucketReady.set(true);
            } catch (Exception e) {
                log.error("Lỗi khởi tạo MinIO bucket '{}'", bucket, e);
                throw new RuntimeException("Không thể kết nối hoặc khởi tạo MinIO storage", e);
            }
        }
    }
}
