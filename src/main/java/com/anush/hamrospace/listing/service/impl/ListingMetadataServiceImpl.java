package com.anush.hamrospace.listing.service.impl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.amenity.dto.response.AmenityResponse;
import com.anush.hamrospace.amenity.entity.Amenity;
import com.anush.hamrospace.amenity.mapper.AmenityMapper;
import com.anush.hamrospace.amenity.repository.AmenityRepository;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.pagination.PaginationUtil;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.listing.dto.request.ListingTypeAmenityRequest;
import com.anush.hamrospace.listing.dto.request.ListingTypeRequest;
import com.anush.hamrospace.listing.dto.request.ListingTypeSpecificationRequest;
import com.anush.hamrospace.listing.dto.request.SpecificationRequest;
import com.anush.hamrospace.listing.dto.response.FormSpecificationResponse;
import com.anush.hamrospace.listing.dto.response.ListingFormConfigResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeAmenityResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeSpecificationResponse;
import com.anush.hamrospace.listing.dto.response.ListingTypeSummaryResponse;
import com.anush.hamrospace.listing.dto.response.SpecificationResponse;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.entity.ListingTypeAmenity;
import com.anush.hamrospace.listing.entity.ListingTypeSpecification;
import com.anush.hamrospace.listing.entity.SpecDefinition;
import com.anush.hamrospace.listing.enums.SpecInputType;
import com.anush.hamrospace.listing.mapper.ListingMetadataMapper;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.repository.ListingTypeAmenityRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.listing.repository.ListingTypeSpecificationRepository;
import com.anush.hamrospace.listing.repository.SpecDefinitionRepository;
import com.anush.hamrospace.listing.service.ListingMetadataService;
import com.anush.hamrospace.user.enums.UserRole;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class ListingMetadataServiceImpl implements ListingMetadataService {

    private final ListingTypeRepository listingTypeRepository;
    private final ListingRepository listingRepository;
    private final SpecDefinitionRepository specificationRepository;
    private final ListingTypeSpecificationRepository typeSpecificationRepository;
    private final ListingTypeAmenityRepository typeAmenityRepository;
    private final AmenityRepository amenityRepository;
    private final ListingMetadataMapper mapper;
    private final AmenityMapper amenityMapper;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ListingTypeResponse> getListingTypes(PaginationRequest paginationRequest) {
        requireAdmin();
        Pageable pageable = PaginationUtil.of(paginationRequest);
        Page<ListingType> page = listingTypeRepository.findAll(pageable);
        return PageResponse.from(page, mapper::toResponse);
    }

    @Override
    public ListingTypeResponse createListingType(ListingTypeRequest request) {
        requireAdmin();
        String code = normalizeListingTypeCode(request.code());
        listingTypeRepository.findByCode(code).ifPresent(existing -> {
            throw duplicateCodeError("Listing type", code, existing.isDeleted());
        });
        ListingType type = new ListingType();
        applyListingType(type, request, code);
        return mapper.toResponse(listingTypeRepository.save(type));
    }

    @Override
    public ListingTypeResponse updateListingType(UUID id, ListingTypeRequest request) {
        requireAdmin();
        ListingType type = findListingType(id);
        String code = normalizeListingTypeCode(request.code());
        listingTypeRepository.findByCode(code)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw duplicateCodeError("Listing type", code, existing.isDeleted());
                });
        applyListingType(type, request, code);
        return mapper.toResponse(listingTypeRepository.save(type));
    }

    @Override
    public ListingTypeResponse toggleListingTypeActive(UUID id) {
        requireAdmin();
        ListingType type = findListingType(id);
        type.setActive(!type.isActive());
        return mapper.toResponse(listingTypeRepository.save(type));
    }

    @Override
    public void disableListingType(UUID id) {
        requireAdmin();
        ListingType type = findListingType(id);
        type.setActive(false);
        listingTypeRepository.save(type);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SpecificationResponse> getSpecifications(PaginationRequest paginationRequest) {
        requireAdmin();
        Pageable pageable = PaginationUtil.of(paginationRequest);
        Page<SpecDefinition> page = specificationRepository.findAll(pageable);
        return PageResponse.from(page, mapper::toResponse);
    }

    @Override
    public SpecificationResponse createSpecification(SpecificationRequest request) {
        requireAdmin();
        String code = normalizeSpecCode(request.code());
        specificationRepository.findByCode(code).ifPresent(existing -> {
            throw duplicateCodeError("Specification", code, existing.isDeleted());
        });
        SpecDefinition definition = new SpecDefinition();
        applySpecification(definition, request, code);
        return mapper.toResponse(specificationRepository.save(definition));
    }

    @Override
    public SpecificationResponse updateSpecification(UUID id, SpecificationRequest request) {
        requireAdmin();
        SpecDefinition definition = findSpecification(id);
        String code = normalizeSpecCode(request.code());
        String currentCode = definition.getCode();
        if (!code.equals(currentCode)) {
            long usage = listingRepository.countBySpecificationKey(currentCode);
            if (usage > 0) {
                throw new ConflictException("Cannot change specification code '" + currentCode + "' because "
                        + usage + " listing(s) still use it. Update the name or label instead.");
            }
        }
        specificationRepository.findByCode(code)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw duplicateCodeError("Specification", code, existing.isDeleted());
                });
        applySpecification(definition, request, code);
        return mapper.toResponse(specificationRepository.save(definition));
    }

    @Override
    public SpecificationResponse toggleSpecificationActive(UUID id) {
        requireAdmin();
        SpecDefinition definition = findSpecification(id);
        definition.setActive(!definition.isActive());
        return mapper.toResponse(specificationRepository.save(definition));
    }

    @Override
    public void disableSpecification(UUID id) {
        requireAdmin();
        SpecDefinition definition = findSpecification(id);
        definition.setActive(false);
        specificationRepository.save(definition);
    }

    @Override
    public ListingTypeSpecificationResponse linkSpecification(ListingTypeSpecificationRequest request) {
        requireAdmin();
        ListingType type = findListingType(request.listingTypeId());
        SpecDefinition definition = findSpecification(request.specificationId());
        if (typeSpecificationRepository.existsByListingTypeIdAndSpecificationId(type.getId(), definition.getId())) {
            throw new BadRequestException("Specification is already linked to this listing type");
        }
        ListingTypeSpecification link = new ListingTypeSpecification();
        link.setListingType(type);
        link.setSpecification(definition);
        applyLink(link, request);
        return mapper.toResponse(typeSpecificationRepository.save(link));
    }

    @Override
    public ListingTypeSpecificationResponse updateSpecificationLink(UUID linkId, ListingTypeSpecificationRequest request) {
        requireAdmin();
        ListingTypeSpecification link = findSpecificationLink(linkId);
        ListingType type = findListingType(request.listingTypeId());
        SpecDefinition definition = findSpecification(request.specificationId());
        typeSpecificationRepository.findByListingTypeIdAndSpecificationId(type.getId(), definition.getId())
                .filter(existing -> !existing.getId().equals(linkId))
                .ifPresent(existing -> {
                    throw new BadRequestException("Specification is already linked to this listing type");
                });
        link.setListingType(type);
        link.setSpecification(definition);
        applyLink(link, request);
        return mapper.toResponse(typeSpecificationRepository.save(link));
    }

    @Override
    public void unlinkSpecification(UUID linkId) {
        requireAdmin();
        ListingTypeSpecification link = findSpecificationLink(linkId);
        typeSpecificationRepository.delete(link);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ListingTypeSpecificationResponse> getTypeSpecifications(UUID listingTypeId) {
        requireAdmin();
        ListingType type = findListingType(listingTypeId);
        return typeSpecificationRepository
                .findByListingTypeIdAndDeletedAtIsNullOrderByDisplayOrderAsc(type.getId())
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    public ListingTypeAmenityResponse linkAmenity(ListingTypeAmenityRequest request) {
        requireAdmin();
        ListingType type = findListingType(request.listingTypeId());
        Amenity amenity = findAmenity(request.amenityId());
        if (typeAmenityRepository.existsByListingTypeIdAndAmenityId(type.getId(), amenity.getId())) {
            throw new BadRequestException("Amenity is already linked to this listing type");
        }
        ListingTypeAmenity link = new ListingTypeAmenity();
        link.setListingType(type);
        link.setAmenity(amenity);
        link.setDisplayOrder(request.displayOrder() == null ? 0 : request.displayOrder());
        return mapper.toResponse(typeAmenityRepository.save(link));
    }

    @Override
    public ListingTypeAmenityResponse updateAmenityLink(UUID linkId, ListingTypeAmenityRequest request) {
        requireAdmin();
        ListingTypeAmenity link = findAmenityLink(linkId);
        ListingType type = findListingType(request.listingTypeId());
        Amenity amenity = findAmenity(request.amenityId());
        typeAmenityRepository.findByListingTypeIdAndAmenityId(type.getId(), amenity.getId())
                .filter(existing -> !existing.getId().equals(linkId))
                .ifPresent(existing -> {
                    throw new BadRequestException("Amenity is already linked to this listing type");
                });
        link.setListingType(type);
        link.setAmenity(amenity);
        link.setDisplayOrder(request.displayOrder() == null ? 0 : request.displayOrder());
        return mapper.toResponse(typeAmenityRepository.save(link));
    }

    @Override
    public void unlinkAmenity(UUID linkId) {
        requireAdmin();
        ListingTypeAmenity link = findAmenityLink(linkId);
        typeAmenityRepository.delete(link);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ListingTypeAmenityResponse> getTypeAmenities(UUID listingTypeId) {
        requireAdmin();
        ListingType type = findListingType(listingTypeId);
        return typeAmenityRepository
                .findByListingTypeIdAndDeletedAtIsNullOrderByDisplayOrderAsc(type.getId())
                .stream()
                .map(mapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ListingTypeSummaryResponse> getActiveListingTypes() {
        return listingTypeRepository.findByActiveTrueAndDeletedAtIsNullOrderByNameAsc().stream()
                .map(mapper::toSummaryResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ListingFormConfigResponse getFormConfig(UUID listingTypeId) {
        // Allow inactive/retired types so existing listings can still resolve
        // their stored listingTypeId and remain editable.
        ListingType type = findListingType(listingTypeId);

        List<FormSpecificationResponse> specifications = typeSpecificationRepository
                .findByListingTypeIdAndSpecificationActiveTrueAndSpecificationDeletedAtIsNullOrderByDisplayOrderAsc(
                        type.getId())
                .stream()
                .map(this::toFormSpecification)
                .toList();

        Map<UUID, AmenityResponse> amenities = new LinkedHashMap<>();
        for (ListingTypeAmenity link : typeAmenityRepository
                .findByListingTypeIdAndAmenityActiveTrueAndAmenityDeletedAtIsNullOrderByDisplayOrderAsc(type.getId())) {
            amenities.put(link.getAmenity().getId(), amenityMapper.toResponse(link.getAmenity()));
        }
        amenityRepository.findByActiveTrue().stream()
                .filter(amenity -> !amenity.isDeleted())
                .filter(amenity -> !typeAmenityRepository.existsByAmenityId(amenity.getId()))
                .sorted(Comparator.comparing(Amenity::getName))
                .forEach(amenity -> amenities.put(amenity.getId(), amenityMapper.toResponse(amenity)));

        return new ListingFormConfigResponse(
                mapper.toSummaryResponse(type),
                specifications,
                new ArrayList<>(amenities.values()));
    }

    private FormSpecificationResponse toFormSpecification(ListingTypeSpecification link) {
        SpecDefinition definition = link.getSpecification();
        return new FormSpecificationResponse(
                definition.getId(),
                definition.getCode(),
                definition.getName(),
                definition.getIcon(),
                definition.getInputType(),
                definition.getUnit(),
                definition.getOptions(),
                link.isRequired(),
                link.isHighlight(),
                link.getDisplayOrder());
    }

    private void applyListingType(ListingType type, ListingTypeRequest request, String code) {
        type.setCode(code);
        type.setName(request.name().trim());
        type.setIcon(request.icon() == null || request.icon().isBlank() ? null : request.icon().trim());
        type.setAllowedPurposes(request.allowedPurposes());
        type.setActive(request.active() == null || request.active());
    }

    private void applySpecification(SpecDefinition definition, SpecificationRequest request, String code) {
        if (request.inputType() == SpecInputType.SELECT
                && (request.options() == null || request.options().isEmpty())) {
            throw new BadRequestException("SELECT specifications require options");
        }
        definition.setCode(code);
        definition.setName(request.name().trim());
        definition.setIcon(request.icon() == null || request.icon().isBlank() ? null : request.icon().trim());
        definition.setInputType(request.inputType());
        definition.setUnit(request.unit() == null || request.unit().isBlank() ? null : request.unit().trim());
        definition.setOptions(request.options() == null ? List.of() : request.options());
        definition.setActive(request.active() == null || request.active());
    }

    private void applyLink(ListingTypeSpecification link, ListingTypeSpecificationRequest request) {
        link.setRequired(Boolean.TRUE.equals(request.required()));
        link.setHighlight(Boolean.TRUE.equals(request.highlight()));
        link.setDisplayOrder(request.displayOrder() == null ? 0 : request.displayOrder());
    }

    private String normalizeListingTypeCode(String code) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Code is required");
        }
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeSpecCode(String code) {
        if (code == null || code.isBlank()) {
            throw new BadRequestException("Code is required");
        }
        return code.trim().toLowerCase(Locale.ROOT);
    }

    private BadRequestException duplicateCodeError(String entityName, String code, boolean deleted) {
        if (deleted) {
            return new BadRequestException(entityName + " code '" + code
                    + "' is already used by a deleted record; restore it or choose another code");
        }
        return new BadRequestException(entityName + " code '" + code + "' already exists");
    }

    private ListingType findListingType(UUID id) {
        return listingTypeRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Listing type not found"));
    }

    private ListingType findActiveListingType(UUID id) {
        ListingType type = findListingType(id);
        if (!type.isActive()) {
            throw new BadRequestException("Listing type is inactive");
        }
        return type;
    }

    private SpecDefinition findSpecification(UUID id) {
        return specificationRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Specification not found"));
    }

    private Amenity findAmenity(UUID id) {
        return amenityRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Amenity not found"));
    }

    private ListingTypeSpecification findSpecificationLink(UUID id) {
        return typeSpecificationRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Specification link not found"));
    }

    private ListingTypeAmenity findAmenityLink(UUID id) {
        return typeAmenityRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Amenity link not found"));
    }

    private void requireAdmin() {
        if (SecurityUtil.getCurrentUser().getRole() != UserRole.ADMIN) {
            throw new AccessDeniedException("Admin access required");
        }
    }
}
