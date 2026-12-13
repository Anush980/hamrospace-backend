package com.anush.hamrospace.listing.service.impl;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.locationtech.jts.geom.Point;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.amenity.entity.Amenity;
import com.anush.hamrospace.amenity.repository.AmenityRepository;
import com.anush.hamrospace.common.dto.request.ContactInfoRequest;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.enums.SubmissionSource;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.pagination.PaginationUtil;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.listing.dto.request.ListingCreateRequest;
import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.listing.dto.request.ListingUpdateRequest;
import com.anush.hamrospace.listing.dto.response.ListingDetailedResponse;
import com.anush.hamrospace.listing.dto.response.ListingSummaryResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.mapper.ListingMapper;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.service.ListingService;
import com.anush.hamrospace.listing.specification.ListingSpecification;
import com.anush.hamrospace.listing.util.SpatialUtils;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class ListingServiceImpl implements ListingService {

    public static final long MAX_LISTINGS_PER_USER = 50L;
    private final ListingRepository listingRepository;
    private final AmenityRepository amenityRepository;
    private final UserRepository userRepository;
    private final ListingMapper listingMapper;
    private final SpatialUtils spatialUtils;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ListingSummaryResponse> getMyListings(ListingFilterRequest filterRequest,
            PaginationRequest paginationRequest) {
        UUID userId = SecurityUtil.getCurrentUserId();
        Pageable pageable = PaginationUtil.of(paginationRequest);

        Specification<Listing> spec = ListingSpecification.buildSpecification(
                userId, filterRequest, centerPoint(filterRequest));
        Page<Listing> listingsPage = listingRepository.findAll(spec, pageable);

        return PageResponse.from(listingsPage, listingMapper::toSummaryResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ListingSummaryResponse> searchListingsPublic(ListingFilterRequest filterRequest,
            PaginationRequest paginationRequest) {

        Pageable pageable = PaginationUtil.of(paginationRequest);
        Specification<Listing> spec = ListingSpecification.buildSpecification(
                null, filterRequest, centerPoint(filterRequest));
        Page<Listing> listingsPage = listingRepository.findAll(spec, pageable);
        return PageResponse.from(listingsPage, listingMapper::toSummaryResponse);
    }

    private Point centerPoint(ListingFilterRequest filter) {
        if (filter == null || filter.latitude() == null || filter.longitude() == null) {
            return null;
        }
        return spatialUtils.createPoint(filter.latitude(), filter.longitude());
    }

    @Override
    @Transactional(readOnly = true)
    public ListingDetailedResponse getListingById(UUID listingId) {
        Listing listing = listingRepository.findByIdAndDeletedAtIsNull(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        return listingMapper.toDetailedResponse(listing);
    }

    @Override
    public ListingDetailedResponse createListing(ListingCreateRequest request) {
        validatePricingType(request.pricingType());
        UUID userId = SecurityUtil.getCurrentUserId();
        long currentListingCount = listingRepository.countByHostIdAndDeletedAtIsNull(userId);

        if (currentListingCount >= MAX_LISTINGS_PER_USER) {
            throw new AccessDeniedException("You can't add more than " + MAX_LISTINGS_PER_USER + " listings");
        }

        User host = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Listing listing = listingMapper.toEntity(request);
        listing.setHost(host);
        listing.setSlug(generateUniqueSlug(request.title()));
        listing.setCoordinates(spatialUtils.createPoint(request.latitude(), request.longitude()));
        listing.setAmenities(resolveAmenities(request.amenityIds()));
        listing.setActive(true);
        listing.setAvailable(true);
        listing.setAvailableFrom(Instant.now());
        listing.setStatus(ListingStatus.ACTIVE);
        if (request.bookingMode() != null) {
            listing.setBookingMode(request.bookingMode());
        }
        listing.setNegotiable(Boolean.TRUE.equals(request.negotiable()));

     applySubmissionSourceAndContact( listing, host, request.isThirdPartyListing(),request.contactInfo(),true);
        Listing saved = listingRepository.save(listing);
        return listingMapper.toDetailedResponse(saved);
    }

    @Override
    public ListingDetailedResponse updateListing(UUID listingId, ListingUpdateRequest request) {
        if (request.pricingType() != null) {
            validatePricingType(request.pricingType());
        }

        Listing existingListing = findOwnedListing(listingId, "You can only update your own listing");

        listingMapper.updateListing(request, existingListing);
        if (request.bookingMode() != null) {
            existingListing.setBookingMode(request.bookingMode());
        }
        if (request.negotiable() != null) {
            existingListing.setNegotiable(request.negotiable());
        }
        if (request.amenityIds() != null) {
            existingListing.setAmenities(resolveAmenities(request.amenityIds()));
        }
        if (request.latitude() != null && request.longitude() != null) {
            existingListing.setCoordinates(spatialUtils.createPoint(request.latitude(), request.longitude()));
        }

         applySubmissionSourceAndContact( existingListing, existingListing.getHost(), request.isThirdPartyListing(), request.contactInfo(),false);

        Listing updated = listingRepository.save(existingListing);
        return listingMapper.toDetailedResponse(updated);
    }

    @Override
    public ListingSummaryResponse toggleActiveStatus(UUID listingId) {
        Listing existingListing = findOwnedListing(listingId, "You can only update your own listing");

        existingListing.setActive(!existingListing.isActive());
        Listing updatedListing = listingRepository.save(existingListing);
        return listingMapper.toSummaryResponse(updatedListing);
    }

    @Override
    public ListingDetailedResponse resubmitListing(UUID listingId) {
        Listing listing = findOwnedListing(listingId, "You can only resubmit your own listing");

        if (listing.getStatus() != ListingStatus.REJECTED) {
            throw new ConflictException("Only rejected listings can be resubmitted");
        }

        listing.setStatus(ListingStatus.PENDING);
        listing.setActive(true);
        listing.setRejectionReason(null);

        Listing updated = listingRepository.save(listing);
        return listingMapper.toDetailedResponse(updated);
    }

    @Override
    public void deleteListing(UUID listingId) {
        Listing existingListing = findOwnedListing(listingId, "You can only delete your own listing");

        existingListing.softDelete();
        listingRepository.save(existingListing);
    }

    private void validatePricingType(PricingType pricingType) {
        if (pricingType != PricingType.PER_MONTH && pricingType != PricingType.PER_NIGHT) {
            throw new BadRequestException("Only PER_MONTH and PER_NIGHT listings are supported");
        }
    }

    private Listing findOwnedListing(UUID listingId, String accessDeniedMessage) {
        UUID userId = SecurityUtil.getCurrentUserId();
        Listing listing = listingRepository.findByIdAndDeletedAtIsNull(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (!listing.getHost().getId().equals(userId)) {
            throw new AccessDeniedException(accessDeniedMessage);
        }
        return listing;
    }

    private Set<Amenity> resolveAmenities(Set<UUID> amenityIds) {
        if (amenityIds == null || amenityIds.isEmpty()) {
            return new HashSet<>();
        }

        List<Amenity> amenities = amenityRepository.findAllById(amenityIds);
        if (amenities.size() != amenityIds.size()
                || amenities.stream().anyMatch(amenity -> !amenity.isActive() || amenity.isDeleted())) {
            throw new BadRequestException("One or more amenities are invalid or inactive");
        }
        return new HashSet<>(amenities);
    }

    private void applySubmissionSourceAndContact(Listing listing, User host, Boolean isThirdPartyListing, ContactInfoRequest contactInfo, boolean isCreate) {


    if (isCreate || isThirdPartyListing != null) {
        if (Boolean.TRUE.equals(isThirdPartyListing)) {
            SubmissionSource source = (SecurityUtil.getCurrentUser().getRole() == UserRole.ADMIN)
                    ? SubmissionSource.ADMIN_CREATED
                    : SubmissionSource.SCOUT_SUBMITTED;
            listing.setSubmissionSource(source);
        } else {
            listing.setSubmissionSource(SubmissionSource.HOST_DIRECT);
        }
    }

    if (listing.getSubmissionSource() != SubmissionSource.HOST_DIRECT) {
        if (contactInfo == null
                || contactInfo.name() == null || contactInfo.name().isBlank()
                || contactInfo.phoneNumber() == null || contactInfo.phoneNumber().isBlank()) {
            throw new BadRequestException("Contact name and phone number are required for third-party listings");
        }
        listing.setName(contactInfo.name().trim());
        listing.setPhoneNumber(contactInfo.phoneNumber().trim());
        listing.setWhatsappNumber(
                contactInfo.whatsappNumber() != null && !contactInfo.whatsappNumber().isBlank()
                        ? contactInfo.whatsappNumber().trim()
                        : contactInfo.phoneNumber().trim());
    } else {
        
        String name = (contactInfo != null && contactInfo.name() != null && !contactInfo.name().isBlank())
                ? contactInfo.name().trim()
                : host.getProfile().getFullName();
        String phone = (contactInfo != null && contactInfo.phoneNumber() != null && !contactInfo.phoneNumber().isBlank())
                ? contactInfo.phoneNumber().trim()
                : host.getProfile().getPhoneNumber();
        String whatsapp = (contactInfo != null && contactInfo.whatsappNumber() != null && !contactInfo.whatsappNumber().isBlank())
                ? contactInfo.whatsappNumber().trim()
                : phone;

        if (name == null || name.isBlank() || phone == null || phone.isBlank()) {
            throw new BadRequestException("Host profile must have a name and phone number, or provide contact info");
        }

        listing.setName(name);
        listing.setPhoneNumber(phone);
        listing.setWhatsappNumber(whatsapp);
    }
}

    private String generateUniqueSlug(String title) {
        String base = title == null ? ""
                : title.toLowerCase(Locale.ROOT)
                        .replaceAll("[^a-z0-9]+", "-")
                        .replaceAll("-+", "-")
                        .replaceAll("^-|-$", "");
        if (base.isBlank()) {
            base = "listing";
        }

        String slug;
        do {
            slug = base + "-" + UUID.randomUUID().toString().substring(0, 8);
        } while (listingRepository.existsBySlug(slug));
        return slug;
    }
}
