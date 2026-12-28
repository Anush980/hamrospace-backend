package com.anush.hamrospace.homeservice.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.storage.dto.request.PresignedUploadRequest;
import com.anush.hamrospace.common.storage.dto.response.PresignedUploadResponse;
import com.anush.hamrospace.homeservice.dto.request.ConfirmHomeServiceImageRequest;
import com.anush.hamrospace.homeservice.dto.request.HomeServiceRequest;
import com.anush.hamrospace.homeservice.dto.response.HomeServiceResponse;
import com.anush.hamrospace.homeservice.dto.response.ServiceCategoryResponse;
import com.anush.hamrospace.homeservice.dto.response.ServiceOfferingTemplateResponse;
import com.anush.hamrospace.homeservice.service.HomeServiceService;
import com.anush.hamrospace.homeservice.service.ServiceCategoryService;
import com.anush.hamrospace.homeservice.service.ServiceOfferingTemplateService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION+ApiPath.HOME_SERVICES)
public class HomeServiceController {

    private final HomeServiceService homeServiceService;
    private final ServiceCategoryService categoryService;
    private final ServiceOfferingTemplateService templateService;

    @GetMapping(ApiPath.CATEGORIES)
    @Operation(summary = "List active home service categories (public)")
    public ApiResponse<List<ServiceCategoryResponse>> categories() {
        return ApiResponse.ok("Service categories fetched", categoryService.getPublicCategories());
    }

    @GetMapping("/templates")
    @Operation(summary = "List active service offering templates (public)")
    public ApiResponse<List<ServiceOfferingTemplateResponse>> templates(
            @RequestParam(required = false) UUID categoryId) {
        return ApiResponse.ok("Service templates fetched", templateService.getPublicTemplates(categoryId));
    }

    @GetMapping
    @Operation(summary = "List home service providers (public, nearest first when location provided)")
    public ApiResponse<PageResponse<HomeServiceResponse>> list(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude,
            @RequestParam(required = false) Double radiusKm,
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Home services fetched",
                homeServiceService.searchPublic(categoryId, city, q, latitude, longitude, radiusKm, paginationRequest));
    }

    @GetMapping(ApiPath.ME)
    @Operation(summary = "List my submitted home service providers (auth)")
    public ApiResponse<PageResponse<HomeServiceResponse>> mine(@Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("My services fetched", homeServiceService.myServices(paginationRequest));
    }

    @PostMapping
    @Operation(summary = "Submit a home service provider for approval (auth)")
    public ApiResponse<HomeServiceResponse> submit(@Valid @RequestBody HomeServiceRequest request) {
        return ApiResponse.ok("Home service submitted for approval", homeServiceService.submit(request));
    }

    @PutMapping(ApiPath.ID)
    @Operation(summary = "Update my submitted home service (auth)")
    public ApiResponse<HomeServiceResponse> updateMine(
            @PathVariable UUID id,
            @Valid @RequestBody HomeServiceRequest request) {
        return ApiResponse.ok("Home service updated", homeServiceService.updateMine(id, request));
    }

    @PatchMapping(ApiPath.ID + "/toggle-active")
    @Operation(summary = "Mark my submitted home service active or inactive (auth)")
    public ApiResponse<HomeServiceResponse> toggleActiveMine(@PathVariable UUID id) {
        return ApiResponse.ok("Home service active status updated", homeServiceService.toggleActiveMine(id));
    }

    @DeleteMapping(ApiPath.ID)
    @Operation(summary = "Delete my submitted home service (auth)")
    public ApiResponse<Void> deleteMine(@PathVariable UUID id) {
        homeServiceService.deleteMine(id);
        return ApiResponse.ok("Home service deleted", null);
    }

    @PostMapping(ApiPath.ID + "/image/presign")
    @Operation(summary = "Generate presigned URL for a home service image (owner only)")
    public ApiResponse<PresignedUploadResponse> presignImageUpload(
            @PathVariable UUID id,
            @Valid @RequestBody PresignedUploadRequest request) {
        return ApiResponse.ok("Presigned upload URL generated",
                homeServiceService.generateImageUploadUrl(id, request));
    }

    @PostMapping(ApiPath.ID + "/image/confirm")
    @Operation(summary = "Confirm a home service image upload (owner only)")
    public ApiResponse<HomeServiceResponse> confirmImageUpload(
            @PathVariable UUID id,
            @Valid @RequestBody ConfirmHomeServiceImageRequest request) {
        return ApiResponse.ok("Home service image uploaded",
                homeServiceService.confirmImageUpload(id, request.objectKey()));
    }

    @DeleteMapping(ApiPath.ID + "/image")
    @Operation(summary = "Remove a home service image (owner only)")
    public ApiResponse<HomeServiceResponse> removeImage(@PathVariable UUID id) {
        return ApiResponse.ok("Home service image removed", homeServiceService.removeImage(id));
    }

    @GetMapping(ApiPath.ID)
    @Operation(summary = "Get home service provider detail (public)")
    public ApiResponse<HomeServiceResponse> get(@PathVariable UUID id,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude) {
        return ApiResponse.ok("Home service fetched", homeServiceService.getPublicById(id, latitude, longitude));
    }
}
