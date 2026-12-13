package com.anush.hamrospace.homeservice.service;

import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.homeservice.dto.request.ServiceOfferingTemplateRequest;
import com.anush.hamrospace.homeservice.dto.response.ServiceOfferingTemplateResponse;

public interface ServiceOfferingTemplateService {

    List<ServiceOfferingTemplateResponse> getPublicTemplates(UUID categoryId);

    List<ServiceOfferingTemplateResponse> getAdminTemplates(UUID categoryId);

    ServiceOfferingTemplateResponse create(ServiceOfferingTemplateRequest request);

    ServiceOfferingTemplateResponse update(UUID id, ServiceOfferingTemplateRequest request);

    void delete(UUID id);
}
