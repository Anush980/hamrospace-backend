package com.anush.hamrospace.homeservice.service;

import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.homeservice.dto.request.ServiceCategoryRequest;
import com.anush.hamrospace.homeservice.dto.response.ServiceCategoryResponse;

public interface ServiceCategoryService {
    List<ServiceCategoryResponse> getPublicCategories();

    List<ServiceCategoryResponse> getAllCategoriesAdmin();

    ServiceCategoryResponse create(ServiceCategoryRequest request);

    ServiceCategoryResponse update(UUID id, ServiceCategoryRequest request);

    void delete(UUID id);
}
