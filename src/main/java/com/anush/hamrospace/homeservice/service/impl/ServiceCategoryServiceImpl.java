package com.anush.hamrospace.homeservice.service.impl;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.http.HttpStatus;

import com.anush.hamrospace.core.exception.ErrorCodes;
import com.anush.hamrospace.core.exception.base.AppException;
import com.anush.hamrospace.homeservice.dto.request.ServiceCategoryRequest;
import com.anush.hamrospace.homeservice.dto.response.ServiceCategoryResponse;
import com.anush.hamrospace.homeservice.entity.ServiceCategory;
import com.anush.hamrospace.homeservice.repository.HomeServiceRepository;
import com.anush.hamrospace.homeservice.repository.ServiceCategoryRepository;
import com.anush.hamrospace.homeservice.service.ServiceCategoryService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ServiceCategoryServiceImpl implements ServiceCategoryService {

    private final ServiceCategoryRepository repo;
    private final HomeServiceRepository homeServiceRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ServiceCategoryResponse> getPublicCategories() {
        return repo.findByActiveTrueAndDeletedAtIsNullOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceCategoryResponse> getAllCategoriesAdmin() {
        return repo.findByDeletedAtIsNullOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public ServiceCategoryResponse create(ServiceCategoryRequest request) {
        String name = request.name().trim();
        repo.findByNameIgnoreCase(name).ifPresent(c -> {
            throw new AppException(HttpStatus.CONFLICT, ErrorCodes.CONFLICT_ERROR,
                    "Service category already exists (including deleted categories)");
        });
        ServiceCategory c = new ServiceCategory();
        apply(c, request, name);
        return toResponse(repo.save(c));
    }

    @Override
    @Transactional
    public ServiceCategoryResponse update(UUID id, ServiceCategoryRequest request) {
        ServiceCategory c = repo.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service category not found"));
        String name = request.name().trim();
        repo.findByNameIgnoreCase(name).ifPresent(existing -> {
            if (!existing.getId().equals(id)) throw new AppException(HttpStatus.CONFLICT, ErrorCodes.CONFLICT_ERROR, "Service category already exists");
        });
        apply(c, request, name);
        return toResponse(repo.save(c));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        ServiceCategory c = repo.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service category not found"));
        if (homeServiceRepository.existsByCategoryIdAndDeletedAtIsNull(id)) {
            throw new AppException(HttpStatus.CONFLICT, ErrorCodes.CONFLICT_ERROR,
                    "Cannot delete a category that still has service providers");
        }
        c.softDelete();
        repo.save(c);
    }

    private void apply(ServiceCategory c, ServiceCategoryRequest r, String name) {
        c.setName(name);
        c.setIconKey(r.iconKey() != null ? r.iconKey().trim() : null);
        c.setDescription(r.description() != null ? r.description().trim() : null);
        if (r.active() != null) c.setActive(r.active());
    }

    private ServiceCategoryResponse toResponse(ServiceCategory c) {
        return new ServiceCategoryResponse(c.getId(), c.getName(), c.getIconKey(), c.getDescription(), c.isActive());
    }
}
