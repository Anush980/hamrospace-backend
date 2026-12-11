package com.anush.hamrospace.homeservice.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.homeservice.dto.request.HomeServiceRequest;
import com.anush.hamrospace.homeservice.dto.response.HomeServiceResponse;
import com.anush.hamrospace.homeservice.dto.response.ServiceCategoryResponse;
import com.anush.hamrospace.homeservice.service.HomeServiceService;
import com.anush.hamrospace.homeservice.service.ServiceCategoryService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION+ApiPath.HOME_SERVICES)
public class HomeServiceController {

    private final HomeServiceService homeServiceService;
    private final ServiceCategoryService categoryService;

    @GetMapping(ApiPath.CATEGORIES)
    @Operation(summary = "List active home service categories (public)")
    public ApiResponse<List<ServiceCategoryResponse>> categories() {
        return ApiResponse.ok("Service categories fetched", categoryService.getPublicCategories());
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
            @RequestParam(required = false, defaultValue = "nearest") String sort,
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Home services fetched",
                homeServiceService.searchPublic(categoryId, city, q, latitude, longitude, radiusKm, sort, paginationRequest));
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

    @GetMapping(ApiPath.ID)
    @Operation(summary = "Get home service provider detail (public)")
    public ApiResponse<HomeServiceResponse> get(@PathVariable UUID id,
            @RequestParam(required = false) Double latitude,
            @RequestParam(required = false) Double longitude) {
        return ApiResponse.ok("Home service fetched", homeServiceService.getPublicById(id, latitude, longitude));
    }
}
