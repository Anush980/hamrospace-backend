package com.anush.hamrospace.listing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.amenity.mapper.AmenityMapper;
import com.anush.hamrospace.amenity.repository.AmenityRepository;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.dto.request.ListingTypeRequest;
import com.anush.hamrospace.listing.dto.request.SpecificationRequest;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.entity.SpecDefinition;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.SpecInputType;
import com.anush.hamrospace.listing.mapper.ListingMetadataMapper;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.repository.ListingTypeAmenityRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.listing.repository.ListingTypeSpecificationRepository;
import com.anush.hamrospace.listing.repository.SpecDefinitionRepository;
import com.anush.hamrospace.listing.service.impl.ListingMetadataServiceImpl;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;

class ListingMetadataServiceImplCodeTest {

    private ListingTypeRepository listingTypeRepository;
    private ListingRepository listingRepository;
    private SpecDefinitionRepository specificationRepository;
    private ListingMetadataMapper mapper;
    private ListingMetadataServiceImpl service;

    @BeforeEach
    void setUp() {
        listingTypeRepository = mock(ListingTypeRepository.class);
        listingRepository = mock(ListingRepository.class);
        specificationRepository = mock(SpecDefinitionRepository.class);
        mapper = mock(ListingMetadataMapper.class);
        service = new ListingMetadataServiceImpl(
                listingTypeRepository,
                listingRepository,
                specificationRepository,
                mock(ListingTypeSpecificationRepository.class),
                mock(ListingTypeAmenityRepository.class),
                mock(AmenityRepository.class),
                mapper,
                mock(AmenityMapper.class));

        UserPrincipal admin = new UserPrincipal(UUID.randomUUID(), "admin@example.com", UserRole.ADMIN, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void creatingSpecificationKeepsCodeLowercase() {
        when(specificationRepository.findByCode("area_sqft")).thenReturn(Optional.empty());
        when(specificationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.createSpecification(new SpecificationRequest(
                "  Area_SqFt ", "Area", "ruler", SpecInputType.NUMBER, "sq. ft.", null, true));

        ArgumentCaptor<SpecDefinition> captor = ArgumentCaptor.forClass(SpecDefinition.class);
        verify(specificationRepository).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("area_sqft");
    }

    @Test
    void updatingSpecificationKeepsCodeLowercase() {
        UUID id = UUID.randomUUID();
        SpecDefinition existing = new SpecDefinition();
        existing.setId(id);
        existing.setCode("area_sqft");
        when(specificationRepository.findByIdAndDeletedAtIsNull(id)).thenReturn(Optional.of(existing));
        when(specificationRepository.findByCode("area_sqft")).thenReturn(Optional.of(existing));
        when(specificationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.updateSpecification(id, new SpecificationRequest(
                "Area_SqFt", "Area", "ruler", SpecInputType.NUMBER, "sq. ft.", null, true));

        assertThat(existing.getCode()).isEqualTo("area_sqft");
    }

    @Test
    void softDeletedSpecificationCodeCollisionGivesClearError() {
        UUID id = UUID.randomUUID();
        SpecDefinition existing = new SpecDefinition();
        existing.setId(id);
        existing.setCode("bedrooms");
        SpecDefinition deleted = new SpecDefinition();
        deleted.setId(UUID.randomUUID());
        deleted.setCode("area_sqft");
        deleted.setDeletedAt(Instant.now());

        when(specificationRepository.findByIdAndDeletedAtIsNull(id)).thenReturn(Optional.of(existing));
        when(specificationRepository.findByCode("area_sqft")).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> service.updateSpecification(id, new SpecificationRequest(
                "AREA_SQFT", "Area", "ruler", SpecInputType.NUMBER, null, null, true)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("deleted");
    }

    @Test
    void softDeletedListingTypeCodeCollisionGivesClearError() {
        UUID id = UUID.randomUUID();
        ListingType existing = new ListingType();
        existing.setId(id);
        existing.setCode("ROOM");
        ListingType deleted = new ListingType();
        deleted.setId(UUID.randomUUID());
        deleted.setCode("FLAT_APARTMENT");
        deleted.setDeletedAt(Instant.now());

        when(listingTypeRepository.findByIdAndDeletedAtIsNull(id)).thenReturn(Optional.of(existing));
        when(listingTypeRepository.findByCode("FLAT_APARTMENT")).thenReturn(Optional.of(deleted));

        assertThatThrownBy(() -> service.updateListingType(id, new ListingTypeRequest(
                "flat_apartment", "Flat", "building", java.util.Set.of(ListingPurpose.FOR_RENT), true)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("deleted");
    }

    @Test
    void renamingCodeOfSpecificationUsedByListingsIsRejected() {
        UUID id = UUID.randomUUID();
        SpecDefinition existing = new SpecDefinition();
        existing.setId(id);
        existing.setCode("bedrooms");
        when(specificationRepository.findByIdAndDeletedAtIsNull(id)).thenReturn(Optional.of(existing));
        when(listingRepository.countBySpecificationKey("bedrooms")).thenReturn(3L);

        assertThatThrownBy(() -> service.updateSpecification(id, new SpecificationRequest(
                "rooms_count", "Bedrooms", "bed", SpecInputType.NUMBER, null, null, true)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Cannot change specification code")
                .hasMessageContaining("3 listing(s)");
        verify(specificationRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void renamingCodeOfUnusedSpecificationIsAllowed() {
        UUID id = UUID.randomUUID();
        SpecDefinition existing = new SpecDefinition();
        existing.setId(id);
        existing.setCode("old_code");
        when(specificationRepository.findByIdAndDeletedAtIsNull(id)).thenReturn(Optional.of(existing));
        when(listingRepository.countBySpecificationKey("old_code")).thenReturn(0L);
        when(specificationRepository.findByCode("new_code")).thenReturn(Optional.empty());
        when(specificationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.updateSpecification(id, new SpecificationRequest(
                "new_code", "Renamed", "ruler", SpecInputType.NUMBER, null, null, true));

        assertThat(existing.getCode()).isEqualTo("new_code");
        assertThat(existing.getName()).isEqualTo("Renamed");
    }

    @Test
    void renamingNameLabelOfUsedSpecificationStaysAllowed() {
        UUID id = UUID.randomUUID();
        SpecDefinition existing = new SpecDefinition();
        existing.setId(id);
        existing.setCode("bedrooms");
        when(specificationRepository.findByIdAndDeletedAtIsNull(id)).thenReturn(Optional.of(existing));
        when(specificationRepository.findByCode("bedrooms")).thenReturn(Optional.of(existing));
        when(specificationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.updateSpecification(id, new SpecificationRequest(
                "bedrooms", "Number of bedrooms", "bed", SpecInputType.NUMBER, null, null, true));

        assertThat(existing.getCode()).isEqualTo("bedrooms");
        assertThat(existing.getName()).isEqualTo("Number of bedrooms");
    }
}
