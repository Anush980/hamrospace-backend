package com.anush.hamrospace.listing.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.anush.hamrospace.common.storage.util.DefaultImageMapper;
import com.anush.hamrospace.listing.dto.response.PublicListingSummaryResponse;
import com.anush.hamrospace.listing.dto.response.PublicListingTypeSummaryResponse;
import com.anush.hamrospace.listing.dto.response.ResolvedSpecificationResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingImage;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.entity.ListingTypeSpecification;
import com.anush.hamrospace.listing.entity.SpecDefinition;
import com.anush.hamrospace.listing.repository.ListingImageRepository;
import com.anush.hamrospace.listing.repository.ListingTypeSpecificationRepository;

import lombok.RequiredArgsConstructor;

/** Builds the slim public list DTO in batches to avoid per-listing queries. */
@Component
@RequiredArgsConstructor
public class PublicListingSummaryAssembler {

    public static final String PUBLIC_SPEC_CODE = "room_type";

    private final ListingImageRepository listingImageRepository;
    private final ListingTypeSpecificationRepository typeSpecificationRepository;
    private final DefaultImageMapper defaultImageMapper;

    public List<PublicListingSummaryResponse> toResponses(List<Listing> listings) {
        if (listings == null || listings.isEmpty()) {
            return List.of();
        }
        List<UUID> listingIds = listings.stream().map(Listing::getId).filter(java.util.Objects::nonNull).toList();
        Set<UUID> typeIds = new HashSet<>();
        for (Listing listing : listings) {
            if (listing.getListingType() != null && listing.getListingType().getId() != null) {
                typeIds.add(listing.getListingType().getId());
            }
        }

        Map<UUID, String> coverKeys = new HashMap<>();
        if (!listingIds.isEmpty()) {
            for (ListingImage image : listingImageRepository.findForListings(listingIds)) {
                if (image.getListing() == null || image.getListing().getId() == null) continue;
                String key = image.getObjectKey();
                if (key == null || key.isBlank()) continue;
                coverKeys.putIfAbsent(image.getListing().getId(), key);
            }
        }

        Map<UUID, ListingTypeSpecification> roomTypeLinks = new HashMap<>();
        if (!typeIds.isEmpty()) {
            for (ListingTypeSpecification link : typeSpecificationRepository
                    .findActiveByListingTypeIdsAndSpecCode(typeIds, PUBLIC_SPEC_CODE)) {
                if (link.getListingType() != null && link.getListingType().getId() != null) {
                    roomTypeLinks.putIfAbsent(link.getListingType().getId(), link);
                }
            }
        }

        List<PublicListingSummaryResponse> out = new ArrayList<>(listings.size());
        for (Listing listing : listings) {
            out.add(toResponse(listing, coverKeys.get(listing.getId()), roomTypeLinks));
        }
        return out;
    }

    private PublicListingSummaryResponse toResponse(Listing listing, String coverKey,
            Map<UUID, ListingTypeSpecification> roomTypeLinks) {
        ListingType type = listing.getListingType();
        PublicListingTypeSummaryResponse typeSummary = type == null ? null
                : new PublicListingTypeSummaryResponse(type.getId(), type.getCode(), type.getName(), type.getIcon());

        List<ResolvedSpecificationResponse> specs = new ArrayList<>();
        if (type != null && type.getId() != null) {
            ListingTypeSpecification link = roomTypeLinks.get(type.getId());
            Object value = listing.getSpecificationValue(PUBLIC_SPEC_CODE);
            if (link != null && value != null) {
                SpecDefinition def = link.getSpecification();
                specs.add(new ResolvedSpecificationResponse(
                        def.getCode(), def.getName(), def.getIcon(), value, def.getUnit(), link.isHighlight()));
            }
        }

        return new PublicListingSummaryResponse(
                listing.getId(),
                listing.getTitle(),
                listing.getSlug(),
                listing.getRent(),
                listing.getPricingType(),
                publicArea(listing.getArea(), listing.getAddress()),
                typeSummary,
                listing.getPurpose(),
                listing.isVerified(),
                listing.isAvailable(),
                listing.getAverageRating(),
                listing.getReviewCount(),
                defaultImageMapper.toListingImageUrl(coverKey),
                listing.isNegotiable(),
                specs);
    }

    static String publicArea(String area, String address) {
        if (area != null && !area.isBlank()) {
            return area.trim();
        }
        if (address == null || address.isBlank()) {
            return "Nepal";
        }
        String[] parts = address.split(",");
        if (parts.length > 2) {
            List<String> kept = new ArrayList<>();
            for (int i = 1; i < parts.length; i++) {
                String part = parts[i].trim();
                if (!part.isEmpty()) kept.add(part);
            }
            if (!kept.isEmpty()) {
                return String.join(", ", kept);
            }
        }
        return address.trim();
    }
}
