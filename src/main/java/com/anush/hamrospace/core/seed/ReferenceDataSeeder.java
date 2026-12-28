package com.anush.hamrospace.core.seed;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.amenity.entity.Amenity;
import com.anush.hamrospace.amenity.enums.AmenityCategory;
import com.anush.hamrospace.amenity.repository.AmenityRepository;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.entity.ListingTypeAmenity;
import com.anush.hamrospace.listing.entity.ListingTypeSpecification;
import com.anush.hamrospace.listing.entity.SpecDefinition;
import com.anush.hamrospace.listing.repository.ListingTypeAmenityRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.listing.repository.ListingTypeSpecificationRepository;
import com.anush.hamrospace.listing.repository.SpecDefinitionRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Shared YAML-controlled reference data seeding (amenities, listing types, specifications and links).
 * Used by both the base (prod) seeder and the dev seeder so environments always share the same metadata.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReferenceDataSeeder {

    private static final List<String> LEGACY_TYPE_CODES = List.of("APARTMENT", "FLAT", "OTHER");

    private final SeedProperties props;
    private final AmenityRepository amenityRepository;
    private final ListingTypeRepository listingTypeRepository;
    private final SpecDefinitionRepository specDefinitionRepository;
    private final ListingTypeSpecificationRepository listingTypeSpecificationRepository;
    private final ListingTypeAmenityRepository listingTypeAmenityRepository;

    @Transactional
    public void seed() {
        log.info("Seeding reference data (overwrite={})", props.isOverwrite());
        seedAmenities();
        seedListingTypes();
        seedSpecifications();
        seedTypeSpecLinks();
        seedTypeAmenityLinks();
        warnIfLegacyListingTypesPresent();
    }

    private void seedAmenities() {
        Map<String, Amenity> existingByName = new LinkedHashMap<>();
        for (Amenity amenity : amenityRepository.findAll()) {
            if (amenity.getName() != null) {
                existingByName.put(amenity.getName().trim().toLowerCase(Locale.ROOT), amenity);
            }
        }

        for (SeedProperties.AmenitySeed seed : props.getAmenities()) {
            if (seed.getName() == null || seed.getName().isBlank()) continue;
            String name = seed.getName().trim();
            String key = name.toLowerCase(Locale.ROOT);
            Amenity existing = existingByName.get(key);
            if (existing != null) {
                if (props.isOverwrite()) {
                    existing.setName(name);
                    existing.setDescription(seed.getDescription());
                    existing.setCategory(parseAmenityCategory(seed.getCategory()));
                    existing.setFeatured(seed.isFeatured());
                    existing.setActive(true);
                    existing.setDeletedAt(null);
                    amenityRepository.save(existing);
                }
                continue;
            }

            Amenity amenity = new Amenity();
            amenity.setName(name);
            amenity.setDescription(seed.getDescription());
            amenity.setCategory(parseAmenityCategory(seed.getCategory()));
            amenity.setFeatured(seed.isFeatured());
            amenity.setActive(true);
            amenityRepository.save(amenity);
            existingByName.put(key, amenity);
        }
    }

    private void seedListingTypes() {
        for (SeedProperties.ListingTypeSeed seed : props.getListingTypes()) {
            if (seed.getCode() == null || seed.getCode().isBlank()) continue;
            String code = seed.getCode().trim().toUpperCase(Locale.ROOT);

            ListingType existing = listingTypeRepository.findByCode(code).orElse(null);
            if (existing != null) {
                if (props.isOverwrite() || existing.isDeleted()) {
                    existing.setCode(code);
                    existing.setName(seed.getName());
                    existing.setIcon(seed.getIcon());
                    existing.setAllowedPurposes(seed.getAllowedPurposes() == null ? Set.of() : new java.util.LinkedHashSet<>(seed.getAllowedPurposes()));
                    existing.setActive(seed.isActive());
                    existing.setDeletedAt(null);
                    listingTypeRepository.save(existing);
                }
                continue;
            }

            ListingType type = new ListingType();
            type.setCode(code);
            type.setName(seed.getName());
            type.setIcon(seed.getIcon());
            type.setAllowedPurposes(seed.getAllowedPurposes() == null ? Set.of() : new java.util.LinkedHashSet<>(seed.getAllowedPurposes()));
            type.setActive(seed.isActive());
            listingTypeRepository.save(type);
        }
    }

    private void seedSpecifications() {
        for (SeedProperties.SpecSeed seed : props.getSpecifications()) {
            if (seed.getCode() == null || seed.getCode().isBlank()) continue;
            String code = seed.getCode().trim().toLowerCase(Locale.ROOT);

            SpecDefinition existing = specDefinitionRepository.findByCode(code).orElse(null);
            if (existing != null) {
                if (props.isOverwrite() || existing.isDeleted()) {
                    existing.setCode(code);
                    existing.setName(seed.getName());
                    existing.setIcon(seed.getIcon());
                    existing.setInputType(seed.getInputType());
                    existing.setUnit(seed.getUnit());
                    existing.setOptions(seed.getOptions() == null ? new ArrayList<>() : new ArrayList<>(seed.getOptions()));
                    existing.setActive(seed.isActive());
                    existing.setDeletedAt(null);
                    specDefinitionRepository.save(existing);
                }
                continue;
            }

            SpecDefinition spec = new SpecDefinition();
            spec.setCode(code);
            spec.setName(seed.getName());
            spec.setIcon(seed.getIcon());
            spec.setInputType(seed.getInputType());
            spec.setUnit(seed.getUnit());
            spec.setOptions(seed.getOptions() == null ? new ArrayList<>() : new ArrayList<>(seed.getOptions()));
            spec.setActive(seed.isActive());
            specDefinitionRepository.save(spec);
        }
    }

    private void seedTypeSpecLinks() {
        for (SeedProperties.TypeSpecLinkSeed seed : props.getTypeSpecLinks()) {
            if (seed.getListingTypeCode() == null || seed.getSpecCode() == null) continue;
            ListingType type = listingTypeRepository.findByCodeAndDeletedAtIsNull(seed.getListingTypeCode().trim().toUpperCase(Locale.ROOT)).orElse(null);
            SpecDefinition spec = specDefinitionRepository.findByCodeAndDeletedAtIsNull(seed.getSpecCode().trim().toLowerCase(Locale.ROOT)).orElse(null);
            if (type == null || spec == null) {
                log.warn("Skipping type-spec link (missing type/spec): {} -> {}", seed.getListingTypeCode(), seed.getSpecCode());
                continue;
            }

            ListingTypeSpecification existing = listingTypeSpecificationRepository
                    .findByListingTypeIdAndSpecificationId(type.getId(), spec.getId())
                    .orElse(null);
            if (existing != null) {
                if (props.isOverwrite() || existing.isDeleted()) {
                    existing.setRequired(seed.isRequired());
                    existing.setHighlight(seed.isHighlight());
                    existing.setDisplayOrder(seed.getDisplayOrder());
                    existing.setDeletedAt(null);
                    listingTypeSpecificationRepository.save(existing);
                }
                continue;
            }

            ListingTypeSpecification link = new ListingTypeSpecification();
            link.setListingType(type);
            link.setSpecification(spec);
            link.setRequired(seed.isRequired());
            link.setHighlight(seed.isHighlight());
            link.setDisplayOrder(seed.getDisplayOrder());
            listingTypeSpecificationRepository.save(link);
        }
    }

    private void seedTypeAmenityLinks() {
        Map<String, Amenity> amenitiesByName = new LinkedHashMap<>();
        for (Amenity amenity : amenityRepository.findAll()) {
            if (amenity.getName() != null) {
                amenitiesByName.put(amenity.getName().trim().toLowerCase(Locale.ROOT), amenity);
            }
        }

        for (SeedProperties.TypeAmenityLinkSeed seed : props.getTypeAmenityLinks()) {
            if (seed.getListingTypeCode() == null || seed.getAmenityName() == null) continue;
            ListingType type = listingTypeRepository.findByCodeAndDeletedAtIsNull(seed.getListingTypeCode().trim().toUpperCase(Locale.ROOT)).orElse(null);
            Amenity amenity = amenitiesByName.get(seed.getAmenityName().trim().toLowerCase(Locale.ROOT));
            if (type == null || amenity == null) {
                log.warn("Skipping type-amenity link (missing type/amenity): {} -> {}", seed.getListingTypeCode(), seed.getAmenityName());
                continue;
            }

            ListingTypeAmenity existing = listingTypeAmenityRepository
                    .findByListingTypeIdAndAmenityId(type.getId(), amenity.getId())
                    .orElse(null);
            if (existing != null) {
                if (props.isOverwrite() || existing.isDeleted()) {
                    existing.setDisplayOrder(seed.getDisplayOrder());
                    existing.setDeletedAt(null);
                    listingTypeAmenityRepository.save(existing);
                }
                continue;
            }

            ListingTypeAmenity link = new ListingTypeAmenity();
            link.setListingType(type);
            link.setAmenity(amenity);
            link.setDisplayOrder(seed.getDisplayOrder());
            listingTypeAmenityRepository.save(link);
        }
    }

    private void warnIfLegacyListingTypesPresent() {
        List<String> present = listingTypeRepository.findAll().stream()
                .filter(type -> type.getDeletedAt() == null)
                .map(ListingType::getCode)
                .filter(LEGACY_TYPE_CODES::contains)
                .distinct()
                .sorted()
                .toList();
        if (!present.isEmpty()) {
            log.warn("Legacy listing types {} are present. Canonical seed types use FLAT_APARTMENT and no OTHER. "
                    + "Preserved databases need db/listing_metadata_canonical_types_migration.sql.", present);
        }
    }

    private AmenityCategory parseAmenityCategory(String category) {
        if (category == null || category.isBlank()) {
            throw new IllegalArgumentException("Amenity category is required");
        }
        try {
            return AmenityCategory.valueOf(category.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown amenity category: " + category, e);
        }
    }
}
