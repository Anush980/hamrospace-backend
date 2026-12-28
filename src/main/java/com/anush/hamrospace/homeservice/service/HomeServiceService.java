package com.anush.hamrospace.homeservice.service;

import java.util.UUID;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.storage.dto.request.PresignedUploadRequest;
import com.anush.hamrospace.common.storage.dto.response.PresignedUploadResponse;
import com.anush.hamrospace.homeservice.dto.request.HomeServiceRequest;
import com.anush.hamrospace.homeservice.dto.response.HomeServiceResponse;

public interface HomeServiceService {
        PageResponse<HomeServiceResponse> searchPublic(UUID categoryId, String city, String q,
                        Double lat, Double lng, Double radiusKm, PaginationRequest pagination);

        PageResponse<HomeServiceResponse> searchAdmin(UUID categoryId, Boolean active, String status, String q,
                        PaginationRequest pagination);

        HomeServiceResponse getPublicById(UUID id, Double lat, Double lng);

        HomeServiceResponse create(HomeServiceRequest request);

        HomeServiceResponse update(UUID id, HomeServiceRequest request);

        void delete(UUID id);

        HomeServiceResponse submit(HomeServiceRequest request);

        HomeServiceResponse updateMine(UUID id, HomeServiceRequest request);

        HomeServiceResponse toggleActiveMine(UUID id);

        void deleteMine(UUID id);

        PageResponse<HomeServiceResponse> myServices(PaginationRequest pagination);

        HomeServiceResponse updateApprovalStatus(UUID id, String status, String reason);

        PresignedUploadResponse generateImageUploadUrl(UUID id, PresignedUploadRequest request);

        HomeServiceResponse confirmImageUpload(UUID id, String objectKey);

        HomeServiceResponse removeImage(UUID id);
}
