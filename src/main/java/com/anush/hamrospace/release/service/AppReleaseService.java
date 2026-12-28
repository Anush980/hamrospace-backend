package com.anush.hamrospace.release.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.core.config.release.AppReleaseProperties;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.release.dto.request.AppReleaseFinalizeRequest;
import com.anush.hamrospace.release.dto.request.AppReleasePresignRequest;
import com.anush.hamrospace.release.dto.response.AdminAppReleaseResponse;
import com.anush.hamrospace.release.dto.response.AppReleasePresignResponse;
import com.anush.hamrospace.release.dto.response.PublicAppReleaseResponse;
import com.anush.hamrospace.release.dto.response.PublicAppReleaseStatusResponse;
import com.anush.hamrospace.release.entity.AppRelease;
import com.anush.hamrospace.release.enums.ReleaseStatus;
import com.anush.hamrospace.release.repository.AppReleaseRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AppReleaseService {

    private final AppReleaseRepository repository;
    private final AppReleaseStorageService storage;
    private final ApkVerificationService verifier;
    private final AppReleaseProperties properties;

    @Transactional(readOnly = true)
    public AppReleasePresignResponse presign(AppReleasePresignRequest request) {
        if (!request.fileName().trim().toLowerCase().endsWith(".apk")) {
            throw new BadRequestException("Only .apk files can be uploaded");
        }
        if (request.size() > properties.getMaxSizeBytes()) {
            throw new BadRequestException("APK size must not exceed " + properties.getMaxSizeBytes() + " bytes");
        }
        return storage.presignUpload(request.fileName(), request.size());
    }

    @Transactional
    public AdminAppReleaseResponse finalizeDraft(AppReleaseFinalizeRequest request) {
        String tempKey = request.objectKey().trim();
        if (!storage.isTemporaryKey(tempKey)) {
            throw new BadRequestException("Invalid upload key");
        }
        long headSize = storage.sizeOf(tempKey);
        if (headSize > properties.getMaxSizeBytes()) {
            storage.deleteTemporary(tempKey);
            throw new BadRequestException("APK is larger than the allowed limit of " + properties.getMaxSizeBytes() + " bytes");
        }

        Path tempFile = null;
        Path finalFile = null;
        String finalKey = null;
        try {
            tempFile = Files.createTempFile("hamrospace-upload-", ".apk");
            AppReleaseStorageService.DownloadedApk downloaded = storage.downloadToTemp(tempKey, tempFile);
            ApkVerificationService.VerifiedApk verified = verifier.verify(tempFile);

            long maxVersion = repository.maxVersionCode();
            if (verified.versionCode() <= maxVersion) {
                throw new BadRequestException("Version code " + verified.versionCode()
                        + " must be higher than the latest uploaded version code (" + maxVersion + ")");
            }

            finalKey = storage.copyToFinalKey(tempKey, verified.versionCode());
            finalFile = Files.createTempFile("hamrospace-final-", ".apk");
            AppReleaseStorageService.DownloadedApk finalCopy = storage.downloadToTemp(finalKey, finalFile);
            if (!finalCopy.sha256().equalsIgnoreCase(downloaded.sha256()) || finalCopy.sizeBytes() != downloaded.sizeBytes()) {
                throw new BadRequestException("APK copy verification failed");
            }
            ApkVerificationService.VerifiedApk finalVerified = verifier.verify(finalFile);
            if (finalVerified.versionCode() != verified.versionCode()
                    || !finalVerified.versionName().equals(verified.versionName())) {
                throw new BadRequestException("APK copy verification failed");
            }

            AppRelease release = new AppRelease();
            release.setStatus(ReleaseStatus.DRAFT);
            release.setVersionName(verified.versionName());
            release.setVersionCode(verified.versionCode());
            release.setReleaseNotes(request.releaseNotes() == null ? null : request.releaseNotes().trim());
            release.setFileSizeBytes(downloaded.sizeBytes());
            release.setSha256(downloaded.sha256());
            release.setObjectKey(finalKey);
            release.setFileName(tempKey.substring(tempKey.lastIndexOf('/') + 1));
            release.setCertificateSha256(verified.certificateSha256());
            release = repository.save(release);
            storage.deleteTemporary(tempKey);
            return toAdmin(release);
        } catch (IOException e) {
            throw new BadRequestException("APK could not be processed");
        } finally {
            deleteQuietly(tempFile);
            deleteQuietly(finalFile);
        }
    }

    @Transactional(readOnly = true)
    public List<AdminAppReleaseResponse> list() {
        return repository.findAllByDeletedAtIsNullOrderByCreatedAtDesc().stream().map(this::toAdmin).toList();
    }

    @Transactional
    public AdminAppReleaseResponse publish(UUID id) {
        AppRelease target = find(id);
        if (target.getStatus() != ReleaseStatus.DRAFT) {
            throw new ConflictException("Only draft releases can be published");
        }
        List<AppRelease> current = repository.findLockedByStatus(ReleaseStatus.PUBLISHED);
        if (!current.isEmpty()) {
            AppRelease active = current.get(0);
            if (target.getVersionCode() <= active.getVersionCode()) {
                throw new BadRequestException("New releases must have a higher version code than the current release");
            }
            active.setStatus(ReleaseStatus.ARCHIVED);
            repository.save(active);
        }
        target.setStatus(ReleaseStatus.PUBLISHED);
        target.setPublishedAt(Instant.now());
        return toAdmin(repository.save(target));
    }

    @Transactional
    public AdminAppReleaseResponse unpublish(UUID id) {
        AppRelease target = find(id);
        if (target.getStatus() != ReleaseStatus.PUBLISHED) {
            throw new ConflictException("Only the published release can be unpublished");
        }
        target.setStatus(ReleaseStatus.ARCHIVED);
        return toAdmin(repository.save(target));
    }

    @Transactional
    public AdminAppReleaseResponse rollback(UUID id) {
        AppRelease target = find(id);
        if (target.getStatus() != ReleaseStatus.ARCHIVED) {
            throw new ConflictException("Only an archived release can be restored");
        }
        List<AppRelease> current = repository.findLockedByStatus(ReleaseStatus.PUBLISHED);
        for (AppRelease active : current) {
            active.setStatus(ReleaseStatus.ARCHIVED);
            repository.save(active);
        }
        target.setStatus(ReleaseStatus.PUBLISHED);
        target.setPublishedAt(Instant.now());
        return toAdmin(repository.save(target));
    }

    @Transactional(readOnly = true)
    public PublicAppReleaseStatusResponse current() {
        var release = repository.findFirstByStatusAndDeletedAtIsNullOrderByPublishedAtDesc(ReleaseStatus.PUBLISHED);
        boolean everPublished = repository.existsByStatusNotAndDeletedAtIsNull(ReleaseStatus.DRAFT);
        return new PublicAppReleaseStatusResponse(release.map(this::toPublic).orElse(null), everPublished);
    }

    private AppRelease find(UUID id) {
        return repository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Release not found"));
    }

    private AdminAppReleaseResponse toAdmin(AppRelease r) {
        return new AdminAppReleaseResponse(
                r.getId(), r.getVersionName(), r.getVersionCode(), r.getReleaseNotes(),
                r.getFileSizeBytes(), r.getSha256(), r.getFileName(), r.getCertificateSha256(),
                r.getStatus(), r.getCreatedAt(), r.getPublishedAt(), storage.downloadUrl(r.getObjectKey()));
    }

    private PublicAppReleaseResponse toPublic(AppRelease r) {
        return new PublicAppReleaseResponse(
                r.getId(), r.getVersionName(), r.getVersionCode(), r.getReleaseNotes(),
                r.getFileSizeBytes(), r.getSha256(), r.getPublishedAt(), storage.downloadUrl(r.getObjectKey()));
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // temp cleanup only
        }
    }
}
