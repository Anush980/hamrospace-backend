package com.anush.hamrospace.release.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.release.dto.response.PublicAppReleaseStatusResponse;
import com.anush.hamrospace.release.service.AppReleaseService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + "/app-releases")
public class PublicAppReleaseController {

    private final AppReleaseService service;

    @GetMapping("/current")
    public ApiResponse<PublicAppReleaseStatusResponse> current() {
        return ApiResponse.ok("Current release fetched", service.current());
    }
}
