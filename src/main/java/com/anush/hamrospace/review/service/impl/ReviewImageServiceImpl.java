package com.anush.hamrospace.review.service.impl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.repository.BookingRepository;
import com.anush.hamrospace.common.storage.dto.request.PresignedUploadRequest;
import com.anush.hamrospace.common.storage.dto.response.PresignedUploadResponse;
import com.anush.hamrospace.common.storage.service.PresignStorageService;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.review.dto.request.ReviewImagePresignRequest;
import com.anush.hamrospace.review.dto.response.ReviewImagePresignResponse;
import com.anush.hamrospace.review.dto.response.ReviewImagePresignResponse.PresignedFileDto;
import com.anush.hamrospace.review.entity.Review;
import com.anush.hamrospace.review.entity.ReviewImage;
import com.anush.hamrospace.review.repository.ReviewRepository;
import com.anush.hamrospace.review.service.ReviewImageService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReviewImageServiceImpl implements ReviewImageService {

    public static final int MAX_REVIEW_IMAGE_COUNT = 3;
    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;

    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;
    private final PresignStorageService storageService;

    @Value("${app.storage.s3.public-domain:}")
    private String publicBaseUrl;

    @Override
    @Transactional(readOnly = true)
    public ReviewImagePresignResponse generatePresignUrls(UUID bookingId, ReviewImagePresignRequest request) {
        Booking booking = getReviewableBooking(bookingId);

        List<ReviewImagePresignRequest.FileItem> files =
                request == null || request.files() == null ? List.of() : request.files();
        if (files.isEmpty()) {
            throw new BadRequestException("At least one file is required");
        }
        if (files.size() > MAX_REVIEW_IMAGE_COUNT) {
            throw new BadRequestException("A review can have at most " + MAX_REVIEW_IMAGE_COUNT + " images");
        }

        String folderPrefix = "reviews/" + booking.getId();
        List<PresignedFileDto> presignedFiles = new ArrayList<>(files.size());
        for (ReviewImagePresignRequest.FileItem file : files) {
            if (file.size() > MAX_FILE_SIZE_BYTES) {
                throw new BadRequestException("File '" + file.fileName() + "' exceeds maximum allowed size");
            }
            PresignedUploadResponse upload = storageService.presignUpload(
                    new PresignedUploadRequest(file.fileName(), file.contentType(), file.size()), folderPrefix);
            presignedFiles.add(new PresignedFileDto(
                    file.fileName(),
                    upload.objectKey(),
                    upload.uploadUrl(),
                    buildPublicUrl(upload.objectKey())));
        }
        return new ReviewImagePresignResponse(presignedFiles);
    }

    @Override
    public void validateAndAttachImages(Review review, List<String> objectKeys) {
        if (review == null) {
            throw new BadRequestException("Review must not be null");
        }
        if (review.getBooking() == null || review.getBooking().getId() == null) {
            throw new BadRequestException("Review booking must not be null");
        }

        List<String> keys = objectKeys == null ? List.of() : objectKeys;
        if (keys.size() > MAX_REVIEW_IMAGE_COUNT) {
            throw new BadRequestException("A review can have at most " + MAX_REVIEW_IMAGE_COUNT + " images");
        }

        String expectedPrefix = "reviews/" + review.getBooking().getId() + "/";
        Set<String> seen = new HashSet<>();
        for (String key : keys) {
            if (key == null || key.isBlank()) {
                throw new BadRequestException("Object key must not be blank");
            }
            if (!seen.add(key)) {
                throw new BadRequestException("Duplicate object key in review: " + key);
            }
            if (!key.startsWith(expectedPrefix)) {
                throw new BadRequestException("Object key does not belong to this booking: " + key);
            }
            if (!storageService.objectExists(key)) {
                throw new BadRequestException("Uploaded object not found in storage: " + key);
            }
        }

        review.clearImages();
        for (int i = 0; i < keys.size(); i++) {
            ReviewImage image = new ReviewImage();
            image.setObjectKey(keys.get(i));
            image.setDisplayOrder(i);
            review.addImage(image);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> toPublicUrls(Review review) {
        if (review == null || review.getImages() == null) {
            return List.of();
        }
        return review.getImages().stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingInt(
                        image -> image.getDisplayOrder() != null ? image.getDisplayOrder() : Integer.MAX_VALUE))
                .map(image -> buildPublicUrl(image.getObjectKey()))
                .filter(url -> url != null && !url.isBlank())
                .toList();
    }

    private Booking getReviewableBooking(UUID bookingId) {
        Booking booking = bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(
                bookingId, SecurityUtil.getCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (booking.getStatus() != BookingStatus.CHECKED_IN
                && booking.getStatus() != BookingStatus.COMPLETED) {
            throw new ConflictException("Only checked-in bookings can be reviewed");
        }
        // Counts admin-removed (soft-deleted) reviews too: image upload is blocked for that booking.
        if (reviewRepository.existsByBookingId(bookingId)) {
            throw new ConflictException("A review already exists for this booking");
        }
        return booking;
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
}
