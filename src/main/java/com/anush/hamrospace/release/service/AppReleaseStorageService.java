package com.anush.hamrospace.release.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.anush.hamrospace.core.config.release.AppReleaseProperties;
import com.anush.hamrospace.core.config.storage.StorageProperties;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.release.dto.response.AppReleasePresignResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@Service
@RequiredArgsConstructor
@Slf4j
public class AppReleaseStorageService {

    public static final String APK_CONTENT_TYPE = "application/vnd.android.package-archive";
    private static final String TMP_PREFIX = "app-releases/tmp/";
    private static final String FINAL_PREFIX = "app-releases/final/";

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final StorageProperties storageProperties;
    private final AppReleaseProperties releaseProperties;

    public AppReleasePresignResponse presignUpload(String fileName, long size) {
        if (fileName == null || !fileName.trim().toLowerCase().endsWith(".apk")) {
            throw new BadRequestException("Only .apk files can be uploaded");
        }
        if (size <= 0 || size > releaseProperties.getMaxSizeBytes()) {
            throw new BadRequestException("APK size must be between 1 byte and " + releaseProperties.getMaxSizeBytes() + " bytes");
        }
        String objectKey = TMP_PREFIX + UUID.randomUUID() + ".apk";
        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(bucket())
                .key(objectKey)
                .contentType(APK_CONTENT_TYPE)
                .build();
        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(storageProperties.getPresignExpirationDuration()))
                .putObjectRequest(put)
                .build();
        PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(presignRequest);
        return new AppReleasePresignResponse(
                presigned.url().toString(),
                objectKey,
                storageProperties.getPresignExpirationDuration());
    }

    public boolean isTemporaryKey(String objectKey) {
        return objectKey != null && objectKey.startsWith(TMP_PREFIX) && objectKey.endsWith(".apk")
                && !objectKey.contains("..");
    }

    public long sizeOf(String objectKey) {
        try {
            return s3Client.headObject(HeadObjectRequest.builder().bucket(bucket()).key(objectKey).build()).contentLength();
        } catch (NoSuchKeyException e) {
            throw new BadRequestException("Uploaded APK was not found. Upload the file again.");
        } catch (S3Exception e) {
            throw new BadRequestException("Uploaded APK could not be read from storage.");
        }
    }

    public DownloadedApk downloadToTemp(String objectKey, Path target) {
        long max = releaseProperties.getMaxSizeBytes();
        try (ResponseInputStream<GetObjectResponse> in = s3Client.getObject(
                GetObjectRequest.builder().bucket(bucket()).key(objectKey).build())) {
            MessageDigest digest = sha256Digest();
            long total = 0;
            byte[] buffer = new byte[8192];
            try (OutputStream out = Files.newOutputStream(target);
                 DigestInputStream dis = new DigestInputStream(in, digest)) {
                int read;
                while ((read = dis.read(buffer)) != -1) {
                    total += read;
                    if (total > max) {
                        throw new BadRequestException("APK is larger than the allowed limit of " + max + " bytes");
                    }
                    out.write(buffer, 0, read);
                }
            }
            if (total == 0) {
                throw new BadRequestException("APK file is empty");
            }
            return new DownloadedApk(total, HexFormat.of().formatHex(digest.digest()));
        } catch (BadRequestException e) {
            deleteQuietly(target);
            throw e;
        } catch (NoSuchKeyException e) {
            deleteQuietly(target);
            throw new BadRequestException("Uploaded APK was not found. Upload the file again.");
        } catch (S3Exception e) {
            deleteQuietly(target);
            throw new BadRequestException("Uploaded APK could not be read from storage.");
        } catch (IOException e) {
            deleteQuietly(target);
            throw new BadRequestException("Uploaded APK could not be processed.");
        }
    }

    public String copyToFinalKey(String temporaryKey, long versionCode) {
        String finalKey = FINAL_PREFIX + versionCode + "-" + UUID.randomUUID() + ".apk";
        try {
            s3Client.copyObject(CopyObjectRequest.builder()
                    .sourceBucket(bucket())
                    .sourceKey(temporaryKey)
                    .destinationBucket(bucket())
                    .destinationKey(finalKey)
                    .metadataDirective("REPLACE")
                    .contentType(APK_CONTENT_TYPE)
                    .build());
            return finalKey;
        } catch (S3Exception e) {
            log.error("Failed to copy APK to final key {}", finalKey, e);
            throw new BadRequestException("APK could not be copied to its final storage location.");
        }
    }

    public void deleteTemporary(String objectKey) {
        if (!isTemporaryKey(objectKey)) {
            return;
        }
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket()).key(objectKey).build());
        } catch (S3Exception e) {
            log.warn("Could not delete temporary APK {}", objectKey, e);
        }
    }

    public String downloadUrl(String objectKey) {
        String publicDomain = storageProperties.getS3().getPublicDomain();
        if (publicDomain == null || publicDomain.isBlank()) {
            return null;
        }
        String base = publicDomain.replaceAll("/+$", "");
        String key = objectKey.replaceAll("^/+", "");
        return base + "/" + key;
    }

    private String bucket() {
        return storageProperties.getS3().getBucketName();
    }

    private static MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // best effort temp cleanup
        }
    }

    public record DownloadedApk(long sizeBytes, String sha256) {
    }
}
