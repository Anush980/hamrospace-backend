package com.anush.hamrospace.homeservice.service.impl;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.core.exception.ErrorCodes;
import com.anush.hamrospace.core.exception.base.AppException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.homeservice.dto.request.ServiceOfferingTemplateRequest;
import com.anush.hamrospace.homeservice.dto.response.ServiceOfferingTemplateResponse;
import com.anush.hamrospace.homeservice.entity.ServiceCategory;
import com.anush.hamrospace.homeservice.entity.ServiceOfferingTemplate;
import com.anush.hamrospace.homeservice.repository.ServiceCategoryRepository;
import com.anush.hamrospace.homeservice.repository.ServiceOfferingTemplateRepository;
import com.anush.hamrospace.homeservice.service.ServiceOfferingTemplateService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ServiceOfferingTemplateServiceImpl implements ServiceOfferingTemplateService {

    private final ServiceOfferingTemplateRepository repo;
    private final ServiceCategoryRepository categoryRepo;

    @Override
    @Transactional(readOnly = true)
    public List<ServiceOfferingTemplateResponse> getPublicTemplates(UUID categoryId) {
        List<ServiceOfferingTemplate> list = categoryId != null
                ? repo.findByCategoryIdAndActiveTrueAndDeletedAtIsNullOrderByNameAsc(categoryId)
                : repo.findByActiveTrueAndDeletedAtIsNullOrderByNameAsc();
        return list.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ServiceOfferingTemplateResponse> getAdminTemplates(UUID categoryId) {
        List<ServiceOfferingTemplate> list = categoryId != null
                ? repo.findByCategoryIdAndDeletedAtIsNullOrderByNameAsc(categoryId)
                : repo.findByDeletedAtIsNullOrderByNameAsc();
        return list.stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public ServiceOfferingTemplateResponse create(ServiceOfferingTemplateRequest request) {
        ServiceCategory category = categoryRepo.findByIdAndDeletedAtIsNull(request.categoryId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service category not found"));
        String name = request.name().trim();
        repo.findByCategoryIdAndNameIgnoreCaseAndDeletedAtIsNull(category.getId(), name)
                .ifPresent(existing -> {
                    throw new ConflictException("Service template already exists in this category");
                });
        ServiceOfferingTemplate tpl = new ServiceOfferingTemplate();
        tpl.setCategory(category);
        tpl.setName(name);
        tpl.setActive(request.active() == null || request.active());
        return toResponse(repo.save(tpl));
    }

    @Override
    @Transactional
    public ServiceOfferingTemplateResponse update(UUID id, ServiceOfferingTemplateRequest request) {
        ServiceOfferingTemplate tpl = repo.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service template not found"));
        ServiceCategory category = categoryRepo.findByIdAndDeletedAtIsNull(request.categoryId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service category not found"));
        String name = request.name().trim();
        repo.findByCategoryIdAndNameIgnoreCaseAndDeletedAtIsNull(category.getId(), name)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new ConflictException("Service template already exists in this category");
                });
        tpl.setCategory(category);
        tpl.setName(name);
        if (request.active() != null) {
            tpl.setActive(request.active());
        }
        return toResponse(repo.save(tpl));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        ServiceOfferingTemplate tpl = repo.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service template not found"));
        tpl.softDelete();
        repo.save(tpl);
    }

    private ServiceOfferingTemplateResponse toResponse(ServiceOfferingTemplate tpl) {
        ServiceCategory cat = tpl.getCategory();
        return new ServiceOfferingTemplateResponse(
                tpl.getId(),
                cat != null ? cat.getId() : null,
                cat != null ? cat.getName() : null,
                tpl.getName(),
                tpl.isActive());
    }
}
