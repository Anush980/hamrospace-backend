package com.anush.hamrospace.listing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.listing.dto.response.ResolvedSpecificationResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.entity.ListingTypeSpecification;
import com.anush.hamrospace.listing.entity.SpecDefinition;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.SpecInputType;
import com.anush.hamrospace.listing.repository.ListingTypeAmenityRepository;
import com.anush.hamrospace.listing.repository.ListingTypeSpecificationRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ListingMetadataValidator {

    public static final String CUSTOM_KEY = "custom";
    private static final int MAX_CUSTOM_ENTRIES = 5;
    private static final int MAX_TEXT_LENGTH = 500;
    private static final int MAX_CUSTOM_NAME_LENGTH = 120;
    private static final int MAX_CUSTOM_VALUE_LENGTH = 255;
    private static final int MAX_CUSTOM_ICON_LENGTH = 255;

    private static final Map<String, BigDecimal> LAND_UNIT_FACTORS = Map.of(
            "Sq. Ft.", BigDecimal.ONE,
            "Ropani", new BigDecimal("5476"),
            "Aana", new BigDecimal("342.25"),
            "Kattha", new BigDecimal("3645"),
            "Dhur", new BigDecimal("182.25"));

    private final ListingTypeSpecificationRepository typeSpecificationRepository;
    private final ListingTypeAmenityRepository typeAmenityRepository;

    public void validatePurpose(ListingType listingType, ListingPurpose purpose) {
        validatePurpose(listingType, purpose, false);
    }

    public void validatePurpose(ListingType listingType, ListingPurpose purpose, boolean allowInactive) {
        if (listingType == null || listingType.isDeleted() || (!allowInactive && !listingType.isActive())) {
            throw new BadRequestException("Listing type is invalid or inactive");
        }
        if (purpose == null) {
            throw new BadRequestException("Listing purpose is required");
        }
        Collection<ListingPurpose> allowed = listingType.getAllowedPurposes();
        if (allowed == null || !allowed.contains(purpose)) {
            throw new BadRequestException("Purpose " + purpose + " is not allowed for listing type "
                    + listingType.getCode());
        }
    }

    public void validateBookingMode(ListingPurpose purpose, com.anush.hamrospace.listing.enums.BookingMode bookingMode) {
        if (purpose == ListingPurpose.FOR_SALE && bookingMode != com.anush.hamrospace.listing.enums.BookingMode.INQUIRY) {
            throw new BadRequestException("FOR_SALE listings must use INQUIRY booking mode");
        }
    }

    public Map<String, Object> validateAndNormalize(ListingType listingType, ListingPurpose purpose,
            Map<String, Object> submitted) {
        return validateAndNormalize(listingType, purpose, submitted, false);
    }

    public Map<String, Object> validateAndNormalize(ListingType listingType, ListingPurpose purpose,
            Map<String, Object> submitted, boolean allowInactive) {
        validatePurpose(listingType, purpose, allowInactive);

        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, ListingTypeSpecification> allowed = allowedLinks(listingType, allowInactive);

        for (Map.Entry<String, Object> entry : (submitted == null ? Map.<String, Object>of() : submitted).entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isBlank()) {
                throw new BadRequestException("Specification key must not be blank");
            }
            if (CUSTOM_KEY.equals(key)) {
                result.put(CUSTOM_KEY, normalizeCustom(entry.getValue()));
                continue;
            }
            ListingTypeSpecification link = allowed.get(key);
            if (link == null) {
                throw new BadRequestException("Specification '" + key + "' is not allowed for listing type "
                        + listingType.getCode());
            }
            Object normalized = normalizeValue(key, entry.getValue(), link.getSpecification());
            if (normalized != null) {
                result.put(key, normalized);
            }
        }

        applyLandAreaNormalization(result);
        validateRequiredLinks(listingType, result);
        return result;
    }

    /**
     * Validates an update of an existing listing. Saved specifications that are no longer
     * linked to the listing type (e.g. legacy data from an old schema) are preserved as-is
     * when unchanged or omitted; adding or changing an unlinked spec is still rejected.
     */
    public Map<String, Object> validateUpdate(ListingType listingType, ListingPurpose purpose,
            Map<String, Object> submitted, Map<String, Object> existing, boolean allowInactive) {
        validatePurpose(listingType, purpose, allowInactive);

        Map<String, Object> existingMap = existing == null ? Map.of() : existing;
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, ListingTypeSpecification> allowed = allowedLinks(listingType, allowInactive);

        for (Map.Entry<String, Object> entry : (submitted == null ? Map.<String, Object>of() : submitted).entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isBlank()) {
                throw new BadRequestException("Specification key must not be blank");
            }
            if (CUSTOM_KEY.equals(key)) {
                result.put(CUSTOM_KEY, normalizeCustom(entry.getValue()));
                continue;
            }
            ListingTypeSpecification link = allowed.get(key);
            if (link == null) {
                if (existingMap.containsKey(key) && sameValue(existingMap.get(key), entry.getValue())) {
                    result.put(key, existingMap.get(key));
                    continue;
                }
                throw new BadRequestException("Specification '" + key + "' is not allowed for listing type "
                        + listingType.getCode());
            }
            Object normalized = normalizeValue(key, entry.getValue(), link.getSpecification());
            if (normalized != null) {
                result.put(key, normalized);
            }
        }

        // Never silently delete stored specs the type no longer links to.
        for (Map.Entry<String, Object> entry : existingMap.entrySet()) {
            String key = entry.getKey();
            if (key == null || key.isBlank() || CUSTOM_KEY.equals(key)) {
                continue;
            }
            if (!allowed.containsKey(key) && !result.containsKey(key)) {
                result.put(key, entry.getValue());
            }
        }

        applyLandAreaNormalization(result);
        validateRequiredLinks(listingType, result);
        return result;
    }

    private Map<String, ListingTypeSpecification> allowedLinks(ListingType listingType, boolean allowInactive) {
        Map<String, ListingTypeSpecification> allowed = new HashMap<>();
        for (ListingTypeSpecification link : activeLinks(listingType.getId())) {
            allowed.put(link.getSpecification().getCode(), link);
        }
        if (allowInactive) {
            // Existing listings must stay editable even when an admin later deactivates
            // a specification that is already stored on the listing.
            for (ListingTypeSpecification link : typeSpecificationRepository
                    .findByListingTypeIdAndDeletedAtIsNullOrderByDisplayOrderAsc(listingType.getId())) {
                allowed.putIfAbsent(link.getSpecification().getCode(), link);
            }
        }
        return allowed;
    }

    private void applyLandAreaNormalization(Map<String, Object> result) {
        Object landArea = result.get("land_area");
        Object landUnit = result.get("land_unit");
        if (landArea instanceof BigDecimal area && landUnit instanceof String unit) {
            BigDecimal factor = LAND_UNIT_FACTORS.get(unit);
            if (factor == null) {
                throw new BadRequestException("Specification 'land_unit' has an invalid option");
            }
            result.put("land_area", area.multiply(factor).setScale(2, RoundingMode.HALF_UP));
            result.put("land_unit", "Sq. Ft.");
        }
    }

    private void validateRequiredLinks(ListingType listingType, Map<String, Object> result) {
        for (ListingTypeSpecification link : activeLinks(listingType.getId())) {
            if (!link.isRequired()) {
                continue;
            }
            Object value = result.get(link.getSpecification().getCode());
            if (value == null || (value instanceof String s && s.isBlank())) {
                throw new BadRequestException("Required specification '" + link.getSpecification().getCode()
                        + "' is missing");
            }
        }
    }

    private boolean sameValue(Object a, Object b) {
        if (Objects.equals(a, b)) {
            return true;
        }
        if (a instanceof Number na && b instanceof Number nb) {
            try {
                return new BigDecimal(na.toString()).compareTo(new BigDecimal(nb.toString())) == 0;
            } catch (NumberFormatException ignored) {
                return false;
            }
        }
        return false;
    }

    public void validateAmenities(ListingType listingType, Set<UUID> amenityIds) {
        if (amenityIds == null || amenityIds.isEmpty()) {
            return;
        }
        for (UUID amenityId : amenityIds) {
            boolean linked = typeAmenityRepository.existsByListingTypeIdAndAmenityId(listingType.getId(), amenityId);
            boolean global = !typeAmenityRepository.existsByAmenityId(amenityId);
            if (!linked && !global) {
                throw new BadRequestException("Amenity " + amenityId
                        + " is not allowed for listing type " + listingType.getCode());
            }
        }
    }

    public List<ResolvedSpecificationResponse> resolve(Listing listing) {
        List<ResolvedSpecificationResponse> result = new ArrayList<>();
        if (listing == null || listing.getListingType() == null) {
            return result;
        }

        for (ListingTypeSpecification link : activeLinks(listing.getListingType().getId())) {
            Object value = listing.getSpecificationValue(link.getSpecification().getCode());
            if (value == null) {
                continue;
            }
            SpecDefinition definition = link.getSpecification();
            result.add(new ResolvedSpecificationResponse(
                    definition.getCode(),
                    definition.getName(),
                    definition.getIcon(),
                    value,
                    definition.getUnit(),
                    link.isHighlight()));
        }

        Object custom = listing.getSpecificationValue(CUSTOM_KEY);
        if (custom instanceof Collection<?> entries) {
            for (Object entry : entries) {
                if (!(entry instanceof Map<?, ?> map)) {
                    continue;
                }
                result.add(new ResolvedSpecificationResponse(
                        CUSTOM_KEY,
                        stringValue(map.get("name")),
                        stringValue(map.get("icon")),
                        stringValue(map.get("value")),
                        null,
                        false));
            }
        }
        return result;
    }

    private List<ListingTypeSpecification> activeLinks(UUID listingTypeId) {
        return typeSpecificationRepository
                .findByListingTypeIdAndSpecificationActiveTrueAndSpecificationDeletedAtIsNullOrderByDisplayOrderAsc(
                        listingTypeId);
    }

    private Object normalizeValue(String key, Object raw, SpecDefinition definition) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof String text && text.isBlank()) {
            return null;
        }
        SpecInputType inputType = definition.getInputType();
        if (inputType == SpecInputType.NUMBER) {
            BigDecimal number = parseNumber(raw);
            if (number == null) {
                throw new BadRequestException("Specification '" + key + "' must be a number");
            }
            return number;
        }
        if (!(raw instanceof String text)) {
            throw new BadRequestException("Specification '" + key + "' must be text");
        }
        String value = text.trim();
        if (value.length() > MAX_TEXT_LENGTH) {
            throw new BadRequestException("Specification '" + key + "' exceeds maximum length");
        }
        if (inputType == SpecInputType.SELECT) {
            List<String> options = definition.getOptions();
            if (options == null || !options.contains(value)) {
                throw new BadRequestException("Specification '" + key + "' has an invalid option");
            }
        }
        return value;
    }

    private BigDecimal parseNumber(Object raw) {
        if (raw instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        if (raw instanceof String text) {
            try {
                return new BigDecimal(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private List<Map<String, Object>> normalizeCustom(Object raw) {
        if (raw == null) {
            return List.of();
        }
        if (!(raw instanceof Collection<?> entries)) {
            throw new BadRequestException("Custom specifications must be an array");
        }
        if (entries.size() > MAX_CUSTOM_ENTRIES) {
            throw new BadRequestException("At most " + MAX_CUSTOM_ENTRIES + " custom specifications are allowed");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> map)) {
                throw new BadRequestException("Each custom specification must be an object");
            }
            String name = stringValue(map.get("name"));
            String value = stringValue(map.get("value"));
            if (name == null || name.isBlank() || value == null || value.isBlank()) {
                throw new BadRequestException("Custom specification name and value are required");
            }
            if (name.length() > MAX_CUSTOM_NAME_LENGTH || value.length() > MAX_CUSTOM_VALUE_LENGTH) {
                throw new BadRequestException("Custom specification name or value is too long");
            }
            String icon = stringValue(map.get("icon"));
            if (icon != null && icon.length() > MAX_CUSTOM_ICON_LENGTH) {
                throw new BadRequestException("Custom specification icon is too long");
            }
            Map<String, Object> normalized = new LinkedHashMap<>();
            if (icon != null && !icon.isBlank()) {
                normalized.put("icon", icon.trim());
            }
            normalized.put("name", name.trim());
            normalized.put("value", value.trim());
            result.add(normalized);
        }
        return result;
    }

    private String stringValue(Object value) {
        return value instanceof String text ? text : null;
    }
}
