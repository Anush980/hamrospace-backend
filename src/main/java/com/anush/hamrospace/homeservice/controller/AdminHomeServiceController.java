package com.anush.hamrospace.homeservice.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.homeservice.dto.request.HomeServiceRequest;
import com.anush.hamrospace.homeservice.dto.request.ServiceCategoryRequest;
import com.anush.hamrospace.homeservice.dto.request.ServiceOfferingTemplateRequest;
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
@RequestMapping(ApiPath.VERSION+ApiPath.ADMIN+ApiPath.HOME_SERVICES)
public class AdminHomeServiceController {

    private final HomeServiceService homeServiceService;
    private final ServiceCategoryService categoryService;
    private final ServiceOfferingTemplateService templateService;

    @GetMapping(ApiPath.CATEGORIES)
    @Operation(summary = "List all service categories (admin)")
    public ApiResponse<List<ServiceCategoryResponse>> categories() {
        return ApiResponse.ok("Service categories fetched", categoryService.getAllCategoriesAdmin());
    }

    @PostMapping(ApiPath.CATEGORIES)
    @Operation(summary = "Create service category (admin)")
    public ApiResponse<ServiceCategoryResponse> createCategory(@Valid @RequestBody ServiceCategoryRequest request) {
        return ApiResponse.ok("Service category created", categoryService.create(request));
    }

    @PutMapping(ApiPath.CATEGORIES+ApiPath.ID)
    @Operation(summary = "Update service category (admin)")
    public ApiResponse<ServiceCategoryResponse> updateCategory(@PathVariable UUID id,
            @Valid @RequestBody ServiceCategoryRequest request) {
        return ApiResponse.ok("Service category updated", categoryService.update(id, request));
    }

    @DeleteMapping(ApiPath.CATEGORIES+ApiPath.ID)
    @Operation(summary = "Delete service category (admin)")
    public ApiResponse<Void> deleteCategory(@PathVariable UUID id) {
        categoryService.delete(id);
        return ApiResponse.ok("Service category deleted", null);
    }

    @GetMapping("/templates")
    @Operation(summary = "List service offering templates (admin)")
    public ApiResponse<List<ServiceOfferingTemplateResponse>> templates(
            @RequestParam(required = false) UUID categoryId) {
        return ApiResponse.ok("Service templates fetched", templateService.getAdminTemplates(categoryId));
    }

    @PostMapping("/templates")
    @Operation(summary = "Create service offering template (admin)")
    public ApiResponse<ServiceOfferingTemplateResponse> createTemplate(
            @Valid @RequestBody ServiceOfferingTemplateRequest request) {
        return ApiResponse.ok("Service template created", templateService.create(request));
    }

    @PutMapping("/templates" + ApiPath.ID)
    @Operation(summary = "Update service offering template (admin)")
    public ApiResponse<ServiceOfferingTemplateResponse> updateTemplate(
            @PathVariable UUID id,
            @Valid @RequestBody ServiceOfferingTemplateRequest request) {
        return ApiResponse.ok("Service template updated", templateService.update(id, request));
    }

    @DeleteMapping("/templates" + ApiPath.ID)
    @Operation(summary = "Delete service offering template (admin)")
    public ApiResponse<Void> deleteTemplate(@PathVariable UUID id) {
        templateService.delete(id);
        return ApiResponse.ok("Service template deleted", null);
    }

    @GetMapping
    @Operation(summary = "List home service providers (admin)")
    public ApiResponse<PageResponse<HomeServiceResponse>> list(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Home services fetched", homeServiceService.searchAdmin(categoryId, active, status, q, paginationRequest));
    }

    @PatchMapping(ApiPath.ID+"/approval")
    @Operation(summary = "Approve/reject home service provider (admin)")
    public ApiResponse<HomeServiceResponse> approval(
            @PathVariable UUID id,
            @RequestParam String status,
            @RequestParam(required = false) String reason) {
        return ApiResponse.ok("Home service approval updated",
                homeServiceService.updateApprovalStatus(id, status, reason));
    }

    @PostMapping
    @Operation(summary = "Create home service provider (admin)")
    public ApiResponse<HomeServiceResponse> create(@Valid @RequestBody HomeServiceRequest request) {
        return ApiResponse.ok("Home service created", homeServiceService.create(request));
    }

    @PutMapping(ApiPath.ID)
    @Operation(summary = "Update home service provider (admin)")
    public ApiResponse<HomeServiceResponse> update(@PathVariable UUID id,
            @Valid @RequestBody HomeServiceRequest request) {
        return ApiResponse.ok("Home service updated", homeServiceService.update(id, request));
    }

    @DeleteMapping(ApiPath.ID)
    @Operation(summary = "Delete home service provider (admin)")
    public ApiResponse<Void> delete(@PathVariable UUID id) {
        homeServiceService.delete(id);
        return ApiResponse.ok("Home service deleted", null);
    }
}
