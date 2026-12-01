package com.anush.hamrospace.review.service;

import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.review.dto.request.ReviewImagePresignRequest;
import com.anush.hamrospace.review.dto.response.ReviewImagePresignResponse;
import com.anush.hamrospace.review.entity.Review;

public interface ReviewImageService {

    ReviewImagePresignResponse generatePresignUrls(UUID bookingId, ReviewImagePresignRequest request);

    void validateAndAttachImages(Review review, List<String> objectKeys);

    List<String> toPublicUrls(Review review);
}
