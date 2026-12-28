package com.anush.hamrospace.listing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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

@ExtendWith(MockitoExtension.class)
class ListingMetadataValidatorTest {

    @Mock
    private ListingTypeSpecificationRepository typeSpecificationRepository;
    @Mock
    private ListingTypeAmenityRepository typeAmenityRepository;

    @InjectMocks
    private ListingMetadataValidator validator;

    @Test
    void normalizesAllowedSpecsAndCustomEntries() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        SpecDefinition bedrooms = spec("bedrooms", SpecInputType.NUMBER, null, null);
        SpecDefinition roomType = spec("room_type", SpecInputType.SELECT, null,
                List.of("ENTIRE_PLACE", "PRIVATE_ROOM", "SHARED_ROOM"));
        stubLinks(link(type, bedrooms, true, true, 1), link(type, roomType, false, false, 2));

        Map<String, Object> input = new LinkedHashMap<>();
        input.put("bedrooms", "2");
        input.put("room_type", " PRIVATE_ROOM ");
        input.put("custom", List.of(Map.of("icon", "sparkles", "name", "View", "value", "Rooftop")));

        Map<String, Object> result = validator.validateAndNormalize(type, ListingPurpose.FOR_RENT, input);

        assertThat(result.get("bedrooms")).isEqualTo(new BigDecimal("2"));
        assertThat(result.get("room_type")).isEqualTo("PRIVATE_ROOM");
        assertThat(result.get("custom")).isEqualTo(List.of(
                Map.of("icon", "sparkles", "name", "View", "value", "Rooftop")));
    }

    @Test
    void rejectsPurposeNotAllowedByType() {
        ListingType land = type(Set.of(ListingPurpose.FOR_SALE));

        assertThatThrownBy(() -> validator.validatePurpose(land, ListingPurpose.FOR_RENT))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsUnknownSpecificationKey() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        stubLinks(link(type, spec("bedrooms", SpecInputType.NUMBER, null, null), true, true, 1));

        assertThatThrownBy(() -> validator.validateAndNormalize(
                type, ListingPurpose.FOR_RENT, Map.of("pets_allowed", "Yes")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsEmptySpecificationMapWhenRequiredSpecExists() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        stubLinks(link(type, spec("bedrooms", SpecInputType.NUMBER, null, null), true, false, 1));

        assertThatThrownBy(() -> validator.validateAndNormalize(
                type, ListingPurpose.FOR_RENT, Map.of()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Required specification 'bedrooms' is missing");
    }

    @Test
    void rejectsNullSpecificationMapWhenRequiredSpecExists() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        stubLinks(link(type, spec("bedrooms", SpecInputType.NUMBER, null, null), true, false, 1));

        assertThatThrownBy(() -> validator.validateAndNormalize(
                type, ListingPurpose.FOR_RENT, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Required specification 'bedrooms' is missing");
    }

    @Test
    void updateAllowsInactiveSpecificationAlreadyOnListing() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        SpecDefinition bedrooms = spec("bedrooms", SpecInputType.NUMBER, null, null);
        ListingTypeSpecification deactivatedLink = link(type, bedrooms, true, false, 1);
        when(typeSpecificationRepository
                .findByListingTypeIdAndSpecificationActiveTrueAndSpecificationDeletedAtIsNullOrderByDisplayOrderAsc(
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of());
        when(typeSpecificationRepository.findByListingTypeIdAndDeletedAtIsNullOrderByDisplayOrderAsc(type.getId()))
                .thenReturn(List.of(deactivatedLink));

        Map<String, Object> result = validator.validateAndNormalize(
                type, ListingPurpose.FOR_RENT, Map.of("bedrooms", "2"), true);

        assertThat(result.get("bedrooms")).isEqualTo(new BigDecimal("2"));
    }

    @Test
    void acceptsEmptySpecificationMapWhenNoRequiredSpecExists() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        stubLinks(link(type, spec("bedrooms", SpecInputType.NUMBER, null, null), false, false, 1));

        assertThat(validator.validateAndNormalize(type, ListingPurpose.FOR_RENT, Map.of())).isEmpty();
    }

    @Test
    void rejectsMoreThanFiveCustomEntries() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        stubLinks();

        List<Map<String, Object>> custom = List.of(
                Map.of("name", "A", "value", "1"),
                Map.of("name", "B", "value", "2"),
                Map.of("name", "C", "value", "3"),
                Map.of("name", "D", "value", "4"),
                Map.of("name", "E", "value", "5"),
                Map.of("name", "F", "value", "6"));

        assertThatThrownBy(() -> validator.validateAndNormalize(
                type, ListingPurpose.FOR_RENT, Map.of("custom", custom)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void resolvesSpecificationsInLinkOrderIncludingCustomEntries() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        SpecDefinition bedrooms = spec("bedrooms", SpecInputType.NUMBER, "bed", null);
        SpecDefinition floor = spec("floor", SpecInputType.NUMBER, "layers", null);
        stubLinks(
                link(type, bedrooms, true, true, 1),
                link(type, floor, false, false, 2));

        Listing listing = new Listing();
        listing.setListingType(type);
        listing.setSpecifications(Map.of(
                "bedrooms", new BigDecimal("2"),
                "floor", 3,
                "custom", List.of(Map.of("name", "Balcony", "value", "South facing", "icon", "sun"))));

        List<ResolvedSpecificationResponse> resolved = validator.resolve(listing);

        assertThat(resolved).extracting(ResolvedSpecificationResponse::code)
                .containsExactly("bedrooms", "floor", "custom");
        assertThat(resolved.get(0).highlight()).isTrue();
        assertThat(resolved.get(0).unit()).isNull();
        assertThat(resolved.get(2).name()).isEqualTo("Balcony");
        assertThat(resolved.get(2).value()).isEqualTo("South facing");
    }

    @Test
    void updatePreservesUnchangedAndOmittedLegacyStoredSpecs() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        SpecDefinition bedrooms = spec("bedrooms", SpecInputType.NUMBER, null, null);
        stubLinks(link(type, bedrooms, true, true, 1));

        Map<String, Object> existing = new LinkedHashMap<>();
        existing.put("bedrooms", new BigDecimal("2"));
        existing.put("beds", new BigDecimal("2"));

        // submitted omits the unlinked legacy key; both must survive
        Map<String, Object> result = validator.validateUpdate(
                type, ListingPurpose.FOR_RENT, Map.of("bedrooms", "2"), existing, true);
        assertThat(result.get("bedrooms")).isEqualTo(new BigDecimal("2"));
        assertThat(result.get("beds")).isEqualTo(new BigDecimal("2"));

        // unchanged legacy key in submitted payload is accepted too
        Map<String, Object> submitted = new LinkedHashMap<>();
        submitted.put("bedrooms", "2");
        submitted.put("beds", new BigDecimal("2"));
        Map<String, Object> result2 = validator.validateUpdate(
                type, ListingPurpose.FOR_RENT, submitted, existing, true);
        assertThat(result2.get("beds")).isEqualTo(new BigDecimal("2"));
    }

    @Test
    void updateRejectsChangedOrNewlyAddedUnlinkedSpec() {
        ListingType type = type(Set.of(ListingPurpose.FOR_RENT));
        SpecDefinition bedrooms = spec("bedrooms", SpecInputType.NUMBER, null, null);
        stubLinks(link(type, bedrooms, true, true, 1));

        Map<String, Object> existing = Map.of("bedrooms", new BigDecimal("2"), "beds", new BigDecimal("2"));
        assertThatThrownBy(() -> validator.validateUpdate(
                type, ListingPurpose.FOR_RENT, Map.of("bedrooms", "2", "beds", "5"), existing, true))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not allowed for listing type");

        assertThatThrownBy(() -> validator.validateUpdate(
                type, ListingPurpose.FOR_RENT, Map.of("bedrooms", "2", "max_guests", "4"), existing, true))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not allowed for listing type");
    }

    private ListingType type(Set<ListingPurpose> purposes) {
        ListingType type = new ListingType();
        type.setId(UUID.randomUUID());
        type.setCode("APARTMENT");
        type.setName("Apartment");
        type.setActive(true);
        type.setAllowedPurposes(purposes);
        return type;
    }

    private SpecDefinition spec(String code, SpecInputType inputType, String icon, List<String> options) {
        SpecDefinition definition = new SpecDefinition();
        definition.setId(UUID.randomUUID());
        definition.setCode(code);
        definition.setName(code);
        definition.setIcon(icon);
        definition.setInputType(inputType);
        definition.setOptions(options == null ? List.of() : options);
        definition.setActive(true);
        return definition;
    }

    private ListingTypeSpecification link(ListingType type, SpecDefinition definition, boolean required,
            boolean highlight, int order) {
        ListingTypeSpecification link = new ListingTypeSpecification();
        link.setListingType(type);
        link.setSpecification(definition);
        link.setRequired(required);
        link.setHighlight(highlight);
        link.setDisplayOrder(order);
        return link;
    }

    private void stubLinks(ListingTypeSpecification... links) {
        when(typeSpecificationRepository
                .findByListingTypeIdAndSpecificationActiveTrueAndSpecificationDeletedAtIsNullOrderByDisplayOrderAsc(
                        org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of(links));
    }
}
