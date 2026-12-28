package com.anush.hamrospace.release.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.release.dto.request.AppReleaseFinalizeRequest;
import com.anush.hamrospace.release.dto.request.AppReleasePresignRequest;
import com.anush.hamrospace.release.dto.response.AdminAppReleaseResponse;
import com.anush.hamrospace.release.dto.response.AppReleasePresignResponse;
import com.anush.hamrospace.release.service.AppReleaseService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.ADMIN + "/app-releases")
@PreAuthorize("hasRole('ADMIN')")
public class AdminAppReleaseController {

    private final AppReleaseService service;

    @PostMapping("/presign")
    public ApiResponse<AppReleasePresignResponse> presign(@Valid @RequestBody AppReleasePresignRequest request) {
        return ApiResponse.ok("Presigned upload URL generated", service.presign(request));
    }

    @PostMapping
    public ApiResponse<AdminAppReleaseResponse> create(@Valid @RequestBody AppReleaseFinalizeRequest request) {
        return ApiResponse.created("Release draft created", service.finalizeDraft(request));
    }

    @GetMapping
    public ApiResponse<List<AdminAppReleaseResponse>> list() {
        return ApiResponse.ok("Releases fetched", service.list());
    }

    @PostMapping("/{id}/publish")
    public ApiResponse<AdminAppReleaseResponse> publish(@PathVariable UUID id) {
        return ApiResponse.ok("Release published", service.publish(id));
    }

    @PostMapping("/{id}/unpublish")
    public ApiResponse<AdminAppReleaseResponse> unpublish(@PathVariable UUID id) {
        return ApiResponse.ok("Release unpublished", service.unpublish(id));
    }

    @PostMapping("/{id}/rollback")
    public ApiResponse<AdminAppReleaseResponse> rollback(@PathVariable UUID id) {
        return ApiResponse.ok("Release rolled back", service.rollback(id));
    }
}
