package com.anush.hamrospace.listing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.amenity.entity.Amenity;
import com.anush.hamrospace.amenity.repository.AmenityRepository;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.dto.request.ListingUpdateRequest;
import com.anush.hamrospace.listing.dto.response.ListingDetailedResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.mapper.ListingMapper;
import com.anush.hamrospace.listing.mapper.ListingMetadataMapper;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.listing.service.impl.ListingServiceImpl;
import com.anush.hamrospace.listing.util.SpatialUtils;
import com.anush.hamrospace.inquiry.repository.ListingInquiryRepository;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class ListingServiceImplTest {

    private static final UUID HOST_ID = UUID.randomUUID();
    private static final UUID LISTING_ID = UUID.randomUUID();
    private static final UUID AMENITY_ID = UUID.randomUUID();
    private static final UUID LISTING_TYPE_ID = UUID.randomUUID();

    @Mock
    private ListingRepository listingRepository;
    @Mock
    private AmenityRepository amenityRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ListingMapper listingMapper;
    @Mock
    private ListingMetadataMapper listingMetadataMapper;
    @Mock
    private ListingTypeRepository listingTypeRepository;
    @Mock
    private ListingMetadataValidator metadataValidator;
    @Mock
    private ListingInquiryRepository inquiryRepository;
    @Mock
    private SpatialUtils spatialUtils;

    @InjectMocks
    private ListingServiceImpl service;

    @BeforeEach
    void setUp() {
        UserPrincipal principal = new UserPrincipal(
                HOST_ID, "host@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void updateListingStaysEditableWhenUnchangedAmenityWasDeletedByAdmin() {
        ListingType type = listingType();
        Amenity deletedAmenity = new Amenity();
        deletedAmenity.setId(AMENITY_ID);
        deletedAmenity.setName("Balcony");
        deletedAmenity.setActive(true);
        deletedAmenity.setDeletedAt(Instant.now());

        Listing listing = listing(type, deletedAmenity);
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(java.util.Optional.of(listing));
        when(amenityRepository.findAllById(Set.of(AMENITY_ID))).thenReturn(List.of(deletedAmenity));
        when(listingRepository.save(any(Listing.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(listingMapper.toDetailedResponse(any(Listing.class)))
                .thenReturn(mock(ListingDetailedResponse.class));
        when(metadataValidator.resolve(any(Listing.class))).thenReturn(List.of());

        ListingUpdateRequest request = updateRequest("Updated title", Set.of(AMENITY_ID));

        service.updateListing(LISTING_ID, request);

        verify(listingRepository).save(listing);
        assertThat(listing.getAmenities()).containsExactly(deletedAmenity);
        // Unchanged amenities are not re-validated as if they were newly attached.
        verify(metadataValidator).validateAmenities(eq(type), eq(Set.of()));
    }

    @Test
    void updateListingRejectsNewlyAddedDeletedAmenity() {
        ListingType type = listingType();
        Listing listing = listing(type);
        Amenity deletedAmenity = new Amenity();
        deletedAmenity.setId(AMENITY_ID);
        deletedAmenity.setName("Balcony");
        deletedAmenity.setActive(true);
        deletedAmenity.setDeletedAt(Instant.now());

        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(java.util.Optional.of(listing));
        when(amenityRepository.findAllById(Set.of(AMENITY_ID))).thenReturn(List.of(deletedAmenity));

        ListingUpdateRequest request = updateRequest("Updated title", Set.of(AMENITY_ID));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.updateListing(LISTING_ID, request))
                .isInstanceOf(com.anush.hamrospace.core.exception.http.BadRequestException.class)
                .hasMessageContaining("invalid or inactive");
    }

    private ListingType listingType() {
        ListingType type = new ListingType();
        type.setId(LISTING_TYPE_ID);
        type.setCode("HOUSE");
        type.setName("House");
        type.setActive(true);
        type.setAllowedPurposes(new java.util.LinkedHashSet<>(List.of(ListingPurpose.FOR_RENT)));
        return type;
    }

    private Listing listing(ListingType type, Amenity... amenities) {
        User host = new User();
        host.setId(HOST_ID);
        host.setEmail("host@example.com");
        com.anush.hamrospace.user.entity.Profile profile = new com.anush.hamrospace.user.entity.Profile();
        profile.setFullName("Host Name");
        profile.setPhoneNumber("+977-9800000000");
        host.setProfile(profile);

        Listing listing = new Listing();
        listing.setId(LISTING_ID);
        listing.setHost(host);
        listing.setListingType(type);
        listing.setPurpose(ListingPurpose.FOR_RENT);
        listing.setPricingType(PricingType.PER_MONTH);
        listing.setBookingMode(BookingMode.DIRECT);
        listing.setSubmissionSource(com.anush.hamrospace.common.enums.SubmissionSource.HOST_DIRECT);
        listing.setTitle("Original title");
        listing.setDescription("desc");
        listing.setAddress("Kathmandu");
        for (Amenity amenity : amenities) {
            listing.getAmenities().add(amenity);
        }
        return listing;
    }

    private ListingUpdateRequest updateRequest(String title, Set<UUID> amenityIds) {
        return new ListingUpdateRequest(
                title, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null,
                null, null, null, amenityIds);
    }
}
