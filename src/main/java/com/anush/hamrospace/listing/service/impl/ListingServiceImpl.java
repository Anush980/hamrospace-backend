package com.anush.hamrospace.listing.service.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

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
import com.anush.hamrospace.inquiry.enums.InquiryStatus;
import com.anush.hamrospace.inquiry.repository.ListingInquiryRepository;
import com.anush.hamrospace.listing.dto.request.ListingCreateRequest;
import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.listing.dto.request.ListingUpdateRequest;
import com.anush.hamrospace.listing.dto.response.ListingDetailedResponse;
import com.anush.hamrospace.listing.dto.response.ListingSummaryResponse;
import com.anush.hamrospace.listing.dto.response.PublicListingSummaryResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.mapper.ListingMapper;
import com.anush.hamrospace.listing.mapper.ListingMetadataMapper;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.listing.service.ListingMetadataValidator;
import com.anush.hamrospace.listing.service.ListingService;
import com.anush.hamrospace.listing.service.PublicListingSummaryAssembler;
import com.anush.hamrospace.listing.specification.ListingSpecification;
import com.anush.hamrospace.listing.util.SpatialUtils;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.repository.UserRepository;

import com.anush.hamrospace.monitoring.MonitoringMetrics;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class ListingServiceImpl implements ListingService {

    public static final long MAX_LISTINGS_PER_USER = 50L;
    private static final ObjectMapper IDEMPOTENCY_MAPPER = new ObjectMapper();

    private static final Set<PricingType> SALE_PRICING_TYPES = Set.of(
            PricingType.TOTAL,
            PricingType.PER_AANA,
            PricingType.PER_ROPANI,
            PricingType.PER_KATTHA,
            PricingType.PER_SQFT);

    private final ListingRepository listingRepository;
    private final AmenityRepository amenityRepository;
    private final UserRepository userRepository;
    private final ListingMapper listingMapper;
    private final ListingMetadataMapper listingMetadataMapper;
    private final ListingTypeRepository listingTypeRepository;
    private final ListingMetadataValidator metadataValidator;
    private final PublicListingSummaryAssembler publicSummaryAssembler;
    private final ListingInquiryRepository inquiryRepository;
    private final SpatialUtils spatialUtils;
    private final MonitoringMetrics monitoringMetrics;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ListingSummaryResponse> getMyListings(ListingFilterRequest filterRequest,
            PaginationRequest paginationRequest) {
        UUID userId = SecurityUtil.getCurrentUserId();
        Pageable pageable = PaginationUtil.of(paginationRequest);

        Specification<Listing> spec = ListingSpecification.buildSpecification(
                userId, filterRequest, centerPoint(filterRequest));
        Page<Listing> listingsPage = listingRepository.findAll(spec, pageable);

        return PageResponse.from(listingsPage, this::toSummaryResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PublicListingSummaryResponse> searchListingsPublic(ListingFilterRequest filterRequest,
            PaginationRequest paginationRequest) {

        Pageable pageable = PaginationUtil.of(paginationRequest);
        Specification<Listing> spec = ListingSpecification.buildSpecification(
                null, filterRequest, centerPoint(filterRequest));
        Page<Listing> listingsPage = listingRepository.findAll(spec, pageable);
        return PageResponse.<PublicListingSummaryResponse>builder()
                .content(publicSummaryAssembler.toResponses(listingsPage.getContent()))
                .page(listingsPage.getNumber())
                .size(listingsPage.getSize())
                .totalElements(listingsPage.getTotalElements())
                .totalPages(listingsPage.getTotalPages())
                .hasNext(listingsPage.hasNext())
                .hasPrevious(listingsPage.hasPrevious())
                .build();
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

        ListingDetailedResponse response = toDetailedResponse(listing);
        if (!canSeePrivateFields(listing)) {
            response = response.withoutPrivateFields();
        }
        if (listing.getBookingMode() != BookingMode.INQUIRY || hasCoordinateAccess(listing)) {
            return response;
        }
        return response.withCoordinates(null, null);
    }

    @Override
    public ListingDetailedResponse createListing(ListingCreateRequest request) {
        return createListing(request, null);
    }

    @Override
    public ListingDetailedResponse createListing(ListingCreateRequest request, String idempotencyKey) {
        UUID userId = SecurityUtil.getCurrentUserId();
        String key = normalizeIdempotencyKey(idempotencyKey);
        String requestHash = key == null ? null : fingerprint(request);
        if (key != null) {
            listingRepository.acquireIdempotencyLock(idempotencyLockKey(userId, key));
            Optional<Listing> existingOpt = listingRepository.findByHostIdAndIdempotencyKey(userId, key);
            if (existingOpt.isPresent()) {
                Listing existing = existingOpt.get();
                if (!requestHash.equals(existing.getIdempotencyRequestHash())) {
                    throw new ConflictException("Idempotency-Key was already used with a different request");
                }
                if (existing.getDeletedAt() != null) {
                    throw new ConflictException("Listing for this Idempotency-Key was deleted");
                }
                return toDetailedResponse(existing);
            }
        }

        long currentListingCount = listingRepository.countByHostIdAndDeletedAtIsNull(userId);

        if (currentListingCount >= MAX_LISTINGS_PER_USER) {
            throw new AccessDeniedException("You can't add more than " + MAX_LISTINGS_PER_USER + " listings");
        }

        User host = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ListingType listingType = findListingType(request.listingTypeId());
        metadataValidator.validatePurpose(listingType, request.purpose());

        BookingMode bookingMode = request.bookingMode() == null ? BookingMode.DIRECT : request.bookingMode();
        metadataValidator.validateBookingMode(request.purpose(), bookingMode);
        validatePricingForPurpose(request.purpose(), request.pricingType());

        Map<String, Object> specifications = metadataValidator.validateAndNormalize(
                listingType, request.purpose(), request.specifications());
        metadataValidator.validateAmenities(listingType, request.amenityIds());

        Listing listing = listingMapper.toEntity(request);
        listing.setHost(host);
        listing.setListingType(listingType);
        listing.setPurpose(request.purpose());
        listing.setSpecifications(specifications);
        listing.setBookingMode(bookingMode);
        listing.setSlug(generateUniqueSlug(request.title()));
        listing.setCoordinates(spatialUtils.createPoint(request.latitude(), request.longitude()));
        listing.setAmenities(resolveAmenities(request.amenityIds()));
        listing.setActive(true);
        listing.setAvailable(true);
        listing.setAvailableFrom(Instant.now());
        listing.setStatus(ListingStatus.ACTIVE);
        listing.setNegotiable(Boolean.TRUE.equals(request.negotiable()));

        if (key != null) {
            listing.setIdempotencyKey(key);
            listing.setIdempotencyRequestHash(requestHash);
        }
        applySubmissionSourceAndContact(listing, host, request.isThirdPartyListing(), request.contactInfo(), true);
        Listing saved = listingRepository.save(listing);
        monitoringMetrics.listingCreatedAfterCommit(request.purpose() == null ? null : request.purpose().name());
        return toDetailedResponse(saved);
    }

    @Override
    public ListingDetailedResponse updateListing(UUID listingId, ListingUpdateRequest request) {
        Listing existingListing = findOwnedListing(listingId, "You can only update your own listing");

        ListingType listingType = request.listingTypeId() == null
                ? existingListing.getListingType()
                : findListingType(request.listingTypeId());
        ListingPurpose purpose = request.purpose() == null ? existingListing.getPurpose() : request.purpose();
        BookingMode bookingMode = request.bookingMode() == null
                ? existingListing.getBookingMode()
                : request.bookingMode();

        boolean keepingExistingType = existingListing.getListingType() != null
                && listingType.getId().equals(existingListing.getListingType().getId());
        metadataValidator.validatePurpose(listingType, purpose, keepingExistingType);
        metadataValidator.validateBookingMode(purpose, bookingMode);
        validatePricingForPurpose(purpose, request.pricingType() == null
                ? existingListing.getPricingType()
                : request.pricingType());

        Map<String, Object> submittedSpecifications = request.specifications() == null
                ? existingListing.getSpecifications()
                : request.specifications();
        Map<String, Object> specifications = metadataValidator.validateUpdate(
                listingType, purpose, submittedSpecifications,
                keepingExistingType ? existingListing.getSpecifications() : Map.of(),
                keepingExistingType);

        Set<UUID> existingAmenityIds = existingListing.getAmenities().stream()
                .map(Amenity::getId).collect(Collectors.toSet());
        Set<UUID> amenityIds = request.amenityIds() == null
                ? existingAmenityIds
                : request.amenityIds();
        // Only newly-attached amenities need to be valid right now; amenities already on the
        // listing stay allowed even if an admin later deactivated/deleted them.
        Set<UUID> newlyAddedAmenityIds = amenityIds.stream()
                .filter(id -> !existingAmenityIds.contains(id))
                .collect(Collectors.toSet());
        metadataValidator.validateAmenities(listingType, newlyAddedAmenityIds);

        listingMapper.updateListing(request, existingListing);
        existingListing.setListingType(listingType);
        existingListing.setPurpose(purpose);
        existingListing.setSpecifications(specifications);
        existingListing.setBookingMode(bookingMode);
        if (request.amenityIds() != null) {
            existingListing.setAmenities(resolveAmenities(amenityIds, existingAmenityIds));
        }
        if (request.latitude() != null && request.longitude() != null) {
            existingListing.setCoordinates(spatialUtils.createPoint(request.latitude(), request.longitude()));
        }

        applySubmissionSourceAndContact(existingListing, existingListing.getHost(), request.isThirdPartyListing(),
                request.contactInfo(), false);

        Listing updated = listingRepository.save(existingListing);
        return toDetailedResponse(updated);
    }

    @Override
    public ListingSummaryResponse toggleActiveStatus(UUID listingId) {
        Listing existingListing = findOwnedListing(listingId, "You can only update your own listing");

        existingListing.setActive(!existingListing.isActive());
        Listing updatedListing = listingRepository.save(existingListing);
        return toSummaryResponse(updatedListing);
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
        return toDetailedResponse(updated);
    }

    @Override
    public void deleteListing(UUID listingId) {
        Listing existingListing = findOwnedListing(listingId, "You can only delete your own listing");

        existingListing.softDelete();
        listingRepository.save(existingListing);
    }

    private void validatePricingForPurpose(ListingPurpose purpose, PricingType pricingType) {
        if (pricingType == null) {
            throw new BadRequestException("Pricing type is required");
        }
        boolean salePricing = SALE_PRICING_TYPES.contains(pricingType);
        if (purpose == ListingPurpose.FOR_SALE && !salePricing) {
            throw new BadRequestException("FOR_SALE listings require a sale pricing type");
        }
        if (purpose == ListingPurpose.FOR_RENT && salePricing) {
            throw new BadRequestException("Sale pricing types cannot be used for FOR_RENT listings");
        }
    }

    private ListingType findListingType(UUID listingTypeId) {
        return listingTypeRepository.findByIdAndDeletedAtIsNull(listingTypeId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing type not found"));
    }

    private Listing findOwnedListing(UUID listingId, String accessDeniedMessage) {
        UUID userId = SecurityUtil.getCurrentUserId();
        Listing listing = listingRepository.findByIdAndDeletedAtIsNull(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (listing.getHost() == null || !listing.getHost().getId().equals(userId)) {
            throw new AccessDeniedException(accessDeniedMessage);
        }
        return listing;
    }

    private Set<Amenity> resolveAmenities(Set<UUID> amenityIds) {
        return resolveAmenities(amenityIds, Set.of());
    }

    private Set<Amenity> resolveAmenities(Set<UUID> amenityIds, Set<UUID> grandfatheredIds) {
        if (amenityIds == null || amenityIds.isEmpty()) {
            return new HashSet<>();
        }

        Map<UUID, Amenity> byId = amenityRepository.findAllById(amenityIds).stream()
                .collect(Collectors.toMap(Amenity::getId, amenity -> amenity, (a, b) -> a));
        Set<Amenity> resolved = new HashSet<>();
        for (UUID id : amenityIds) {
            Amenity amenity = byId.get(id);
            boolean invalid = amenity == null || !amenity.isActive() || amenity.isDeleted();
            if (invalid) {
                if (grandfatheredIds.contains(id)) {
                    if (amenity != null) {
                        resolved.add(amenity);
                    }
                    continue;
                }
                throw new BadRequestException("One or more amenities are invalid or inactive");
            }
            resolved.add(amenity);
        }
        return resolved;
    }

    private ListingSummaryResponse toSummaryResponse(Listing listing) {
        ListingSummaryResponse response = listingMapper.toSummaryResponse(listing);
        return response.withMetadata(
                listingMetadataMapper.toSummaryResponse(listing.getListingType()),
                metadataValidator.resolve(listing));
    }

    private ListingDetailedResponse toDetailedResponse(Listing listing) {
        ListingDetailedResponse response = listingMapper.toDetailedResponse(listing);
        return response.withMetadata(
                listingMetadataMapper.toSummaryResponse(listing.getListingType()),
                metadataValidator.resolve(listing));
    }

    private String normalizeIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null) return null;
        String key = idempotencyKey.trim();
        if (key.isEmpty()) return null;
        if (key.length() > 255) {
            throw new BadRequestException("Idempotency-Key must be at most 255 characters");
        }
        return key;
    }

    private long idempotencyLockKey(UUID hostId, String key) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((hostId + "\u0000" + key).getBytes(StandardCharsets.UTF_8));
            long value = 0L;
            for (int i = 0; i < 8; i++) {
                value = (value << 8) | (bytes[i] & 0xffL);
            }
            return value;
        } catch (Exception e) {
            throw new IllegalStateException("Could not compute idempotency lock key", e);
        }
    }

    private String fingerprint(ListingCreateRequest request) {
        try {
            JsonNode normalized = normalizeJson(IDEMPOTENCY_MAPPER.valueToTree(request));
            String canonical = IDEMPOTENCY_MAPPER.writeValueAsString(normalized);
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Could not fingerprint listing request", e);
        }
    }

    private JsonNode normalizeJson(JsonNode node) {
        if (node == null || node.isNull()) return node;
        if (node.isObject()) {
            ObjectNode sorted = IDEMPOTENCY_MAPPER.createObjectNode();
            java.util.List<String> names = new ArrayList<>();
            node.fieldNames().forEachRemaining(names::add);
            names.sort(String::compareTo);
            for (String name : names) {
                sorted.set(name, normalizeJson(node.get(name)));
            }
            return sorted;
        }
        if (node.isArray()) {
            ArrayNode array = IDEMPOTENCY_MAPPER.createArrayNode();
            for (JsonNode child : node) {
                array.add(normalizeJson(child));
            }
            return array;
        }
        return node;
    }

    private boolean canSeePrivateFields(Listing listing) {
        UUID viewerId = SecurityUtil.getCurrentUserIdOrNull();
        if (viewerId == null) {
            return false;
        }
        if (listing.getHost() != null && viewerId.equals(listing.getHost().getId())) {
            return true;
        }
        return SecurityUtil.getCurrentUser().getRole() == UserRole.ADMIN;
    }

    private boolean hasCoordinateAccess(Listing listing) {
        UUID viewerId = SecurityUtil.getCurrentUserIdOrNull();
        if (viewerId == null) {
            return false;
        }
        if (listing.getHost() != null && viewerId.equals(listing.getHost().getId())) {
            return true;
        }
        if (SecurityUtil.getCurrentUser().getRole() == UserRole.ADMIN) {
            return true;
        }
        return inquiryRepository.existsByListingIdAndInquirerIdAndStatusAndDeletedAtIsNull(
                listing.getId(), viewerId, InquiryStatus.ACCEPTED);
    }

    private void applySubmissionSourceAndContact(Listing listing, User host, Boolean isThirdPartyListing,
            ContactInfoRequest contactInfo, boolean isCreate) {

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
