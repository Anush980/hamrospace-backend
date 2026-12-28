package com.anush.hamrospace.listing.service.impl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.anush.hamrospace.common.storage.dto.request.PresignedUploadRequest;
import com.anush.hamrospace.common.storage.dto.response.PresignedUploadResponse;
import com.anush.hamrospace.common.storage.service.PresignStorageService;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.exception.http.UnauthorizedAccessException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.listing.dto.request.ListingImagePresignRequest;
import com.anush.hamrospace.listing.dto.request.ListingImageSyncRequest;
import com.anush.hamrospace.listing.dto.response.ListingImagePresignResponse;
import com.anush.hamrospace.listing.dto.response.ListingImagePresignResponse.PresignedFileDto;
import com.anush.hamrospace.listing.dto.response.ListingImageResponse;
import com.anush.hamrospace.listing.dto.response.ListingImageResponse.ListingImageDto;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingImage;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.service.ListingImageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ListingImageServiceImpl implements ListingImageService {

    private static final int MAX_LISTING_IMAGE_COUNT = 10;
    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024; // 5 MB

    private final ListingRepository listingRepository;
    private final PresignStorageService storageService;

    @Value("${app.storage.s3.public-domain:}")
    private String publicBaseUrl;

    @Override
    @Transactional(readOnly = true)
    public ListingImagePresignResponse generatePresignUrls(UUID listingId, ListingImagePresignRequest request) {
        Listing listing = getHostedListingOrThrow(listingId);

        List<ListingImagePresignRequest.FileItem> files = request == null || request.files() == null ? List.of()
                : request.files();
        if (files.isEmpty()) {
            throw new BadRequestException("At least one file is required.");
        }
        if (files.size() > MAX_LISTING_IMAGE_COUNT) {
            throw new BadRequestException("Cannot request more than " + MAX_LISTING_IMAGE_COUNT + " files at once.");
        }

        String folderPrefix = "listings/" + listing.getId();
        List<PresignedFileDto> presignedFiles = new ArrayList<>(files.size());

        for (ListingImagePresignRequest.FileItem file : files) {
            if (file.size() > MAX_FILE_SIZE_BYTES) {
                throw new BadRequestException("File '" + file.fileName() + "' exceeds maximum allowed size.");
            }

            PresignedUploadRequest uploadRequest = new PresignedUploadRequest(file.fileName(), file.contentType(),
                    file.size());
            PresignedUploadResponse upload = storageService.presignUpload(uploadRequest, folderPrefix);
            String objectKey = upload.objectKey();

            presignedFiles.add(new PresignedFileDto(
                    file.fileName(),
                    objectKey,
                    upload.uploadUrl(),
                    buildPublicUrl(objectKey)));
        }

        return new ListingImagePresignResponse(presignedFiles);
    }

    @Override
    public ListingImageResponse syncListingImages(UUID listingId, ListingImageSyncRequest request) {
        Listing listing = getHostedListingOrThrow(listingId);
        List<String> keys = request == null || request.objectKeys() == null ? List.of() : request.objectKeys();

        List<String> removedKeys = syncImagesForListing(listing, keys);
        scheduleStorageDeletionAfterCommit(removedKeys);

        return buildGalleryResponse(listing);
    }

    @Override
    public List<String> syncImagesForListing(Listing listing, List<String> orderedObjectKeys) {
        Objects.requireNonNull(listing, "Listing must not be null.");
        List<String> keys = orderedObjectKeys == null ? List.of() : orderedObjectKeys;

        if (keys.size() > MAX_LISTING_IMAGE_COUNT) {
            throw new BadRequestException("A listing cannot have more than " + MAX_LISTING_IMAGE_COUNT + " images.");
        }

        String listingPrefix = "listings/" + listing.getId() + "/";
        Set<String> seenKeys = new HashSet<>();
        for (String key : keys) {
            if (key == null || key.isBlank()) {
                throw new BadRequestException("Object key must not be blank.");
            }
            if (!key.startsWith(listingPrefix)) {
                throw new BadRequestException("Object key does not belong to this listing: " + key);
            }
            if (!seenKeys.add(key)) {
                throw new BadRequestException("Duplicate object key in gallery sync request: " + key);
            }
        }

        List<ListingImage> currentImages = listing.getImages();
        Map<String, ListingImage> existingByKey = new LinkedHashMap<>();
        for (ListingImage img : currentImages) {
            existingByKey.put(img.getObjectKey(), img);
        }

        List<ListingImage> toRemove = new ArrayList<>();
        List<String> removedObjectKeys = new ArrayList<>();
        for (ListingImage existing : currentImages) {
            if (!seenKeys.contains(existing.getObjectKey())) {
                toRemove.add(existing);
                removedObjectKeys.add(existing.getObjectKey());
            }
        }
        for (ListingImage removed : toRemove) {
            listing.removeImage(removed);
        }

        List<ListingImage> syncedImages = new ArrayList<>(keys.size());
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            ListingImage image = existingByKey.get(key);
            if (image == null) {
                if (!storageService.objectExists(key)) {
                    throw new BadRequestException("Uploaded object not found in storage: " + key);
                }
                image = new ListingImage();
                image.setObjectKey(key);
                listing.addImage(image);
            }
            image.setDisplayOrder(i);
            image.setAltText(buildAltText(listing, i));
            syncedImages.add(image);
        }

        currentImages.clear();
        currentImages.addAll(syncedImages);

        listingRepository.save(listing);
        return removedObjectKeys;
    }

    @Override
    public void deleteObjectsFromStorage(List<String> objectKeys) {
        if (objectKeys == null || objectKeys.isEmpty()) {
            return;
        }
        for (String key : objectKeys) {
            if (key == null || key.isBlank()) {
                continue;
            }
            try {
                storageService.deleteObject(key);
            } catch (Exception ex) {
                log.warn("Failed to delete object '{}' from storage: {}", key, ex.getMessage(), ex);
            }
        }
    }

    private Listing getHostedListingOrThrow(UUID listingId) {
        Listing listing = listingRepository.findByIdAndDeletedAtIsNull(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found with id: " + listingId));

        UUID currentUserId = SecurityUtil.getCurrentUserId();
        if (listing.getHost() == null || !Objects.equals(listing.getHost().getId(), currentUserId)) {
            throw new UnauthorizedAccessException("You do not have permission to modify images for this listing.");
        }
        return listing;
    }

    private String buildPublicUrl(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || publicBaseUrl == null || publicBaseUrl.isBlank()) {
            return null;
        }
        String base = publicBaseUrl.endsWith("/")
                ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1)
                : publicBaseUrl;
        String key = objectKey.startsWith("/") ? objectKey.substring(1) : objectKey;
        return base + "/" + key;
    }

    private String buildAltText(Listing listing, int displayOrder) {
        String title = listing.getTitle() == null ? "Property Listing" : listing.getTitle().trim();
        String location = listing.getAddress() == null || listing.getAddress().isBlank()
                ? ""
                : " at " + listing.getAddress().trim();
        String prefix = title + location;
        return displayOrder == 0
                ? prefix + " - Cover Photo"
                : prefix + " - Photo " + (displayOrder + 1);
    }

    private ListingImageResponse buildGalleryResponse(Listing listing) {
        List<ListingImageDto> dtos = listing.getImages().stream()
                .sorted(Comparator
                        .comparingInt(img -> img.getDisplayOrder() != null ? img.getDisplayOrder() : Integer.MAX_VALUE))
                .map(img -> new ListingImageDto(
                        img.getId(),
                        img.getObjectKey(),
                        buildPublicUrl(img.getObjectKey()),
                        img.getAltText(),
                        img.getDisplayOrder()))
                .toList();

        String coverKey = listing.getCoverImageObjectKey();
        String coverUrl = buildPublicUrl(coverKey);
        return new ListingImageResponse(coverUrl, dtos);
    }

    private void scheduleStorageDeletionAfterCommit(List<String> removedKeys) {
        if (removedKeys == null || removedKeys.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteObjectsFromStorage(removedKeys);
                }
            });
        } else {
            deleteObjectsFromStorage(removedKeys);
        }
    }
}