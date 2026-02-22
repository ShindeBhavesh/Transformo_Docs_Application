package com.docconvert.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Duration;

@Service
@Slf4j
public class S3Service {

    @Value("${aws.s3.bucket-name:}")
    private String bucketName;

    @Value("${aws.s3.region:us-east-1}")
    private String region;

    @Value("${aws.access-key:}")
    private String accessKey;

    @Value("${aws.secret-key:}")
    private String secretKey;

    private S3Client s3Client;
    private S3Presigner s3Presigner;
    private boolean isConfigured = false;

    @PostConstruct
    public void init() {
        try {
            if (accessKey != null && !accessKey.isEmpty() && !accessKey.startsWith("YOUR_") &&
                    secretKey != null && !secretKey.isEmpty() && !secretKey.startsWith("YOUR_") &&
                    bucketName != null && !bucketName.isEmpty()) {

                AwsBasicCredentials credentials = AwsBasicCredentials.create(accessKey, secretKey);
                StaticCredentialsProvider credentialsProvider = StaticCredentialsProvider.create(credentials);

                s3Client = S3Client.builder()
                        .region(Region.of(region))
                        .credentialsProvider(credentialsProvider)
                        .build();

                s3Presigner = S3Presigner.builder()
                        .region(Region.of(region))
                        .credentialsProvider(credentialsProvider)
                        .build();

                isConfigured = true;
                log.info("AWS S3 client initialized successfully for bucket: {}", bucketName);
            } else {
                log.warn("AWS S3 credentials not configured. Using local storage only.");
            }
        } catch (Exception e) {
            log.error("Failed to initialize S3 client: {}", e.getMessage());
        }
    }

    @PreDestroy
    public void cleanup() {
        if (s3Client != null) {
            s3Client.close();
        }
        if (s3Presigner != null) {
            s3Presigner.close();
        }
    }

    public String uploadFile(MultipartFile file, Long userId, String fileName) throws IOException {
        if (!isConfigured) {
            log.debug("S3 not configured, skipping upload");
            return null;
        }

        String key = String.format("users/%d/uploads/%s", userId, fileName);

        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentType(file.getContentType())
                    .contentLength(file.getSize())
                    .build();

            s3Client.putObject(request, RequestBody.fromBytes(file.getBytes()));
            log.info("File uploaded to S3: {}", key);
            return key;
        } catch (S3Exception e) {
            log.error("S3 upload failed: {}", e.getMessage());
            throw new RuntimeException("Failed to upload to S3: " + e.getMessage(), e);
        }
    }

    public String uploadBytes(byte[] bytes, Long userId, String fileName, String contentType) {
        if (!isConfigured) {
            log.debug("S3 not configured, skipping upload");
            return null;
        }

        String key = String.format("users/%d/converted/%s", userId, fileName);

        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .contentType(contentType)
                    .contentLength((long) bytes.length)
                    .build();

            s3Client.putObject(request, RequestBody.fromBytes(bytes));
            log.info("Converted file uploaded to S3: {}", key);
            return key;
        } catch (S3Exception e) {
            log.error("S3 upload failed: {}", e.getMessage());
            throw new RuntimeException("Failed to upload to S3: " + e.getMessage(), e);
        }
    }

    public byte[] downloadFile(String key) {
        if (!isConfigured) {
            throw new RuntimeException("S3 not configured");
        }

        try {
            GetObjectRequest request = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();

            return s3Client.getObjectAsBytes(request).asByteArray();
        } catch (S3Exception e) {
            log.error("S3 download failed: {}", e.getMessage());
            throw new RuntimeException("Failed to download from S3: " + e.getMessage(), e);
        }
    }

    public void deleteFile(String key) {
        if (!isConfigured) {
            log.debug("S3 not configured, skipping delete");
            return;
        }

        try {
            DeleteObjectRequest request = DeleteObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();

            s3Client.deleteObject(request);
            log.info("File deleted from S3: {}", key);
        } catch (S3Exception e) {
            log.error("S3 delete failed: {}", e.getMessage());
        }
    }

    public String getFileUrl(String key) {
        if (!isConfigured || key == null) {
            return null;
        }
        return String.format("https://%s.s3.%s.amazonaws.com/%s", bucketName, region, key);
    }

    public String getPresignedUrl(String key, int expirationMinutes) {
        if (!isConfigured || key == null) {
            return null;
        }

        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();

            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofMinutes(expirationMinutes))
                    .getObjectRequest(getObjectRequest)
                    .build();

            PresignedGetObjectRequest presignedRequest = s3Presigner.presignGetObject(presignRequest);
            return presignedRequest.url().toString();
        } catch (S3Exception e) {
            log.error("Failed to generate presigned URL: {}", e.getMessage());
            return null;
        }
    }

    public boolean fileExists(String key) {
        if (!isConfigured) {
            return false;
        }

        try {
            HeadObjectRequest request = HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(key)
                    .build();

            s3Client.headObject(request);
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            log.error("Error checking file existence: {}", e.getMessage());
            return false;
        }
    }

    public boolean isConfigured() {
        return isConfigured;
    }
}