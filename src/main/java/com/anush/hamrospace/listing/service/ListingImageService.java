package com.anush.hamrospace.listing.service;

import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.listing.dto.request.ListingImagePresignRequest;
import com.anush.hamrospace.listing.dto.request.ListingImageSyncRequest;
import com.anush.hamrospace.listing.dto.response.ListingImagePresignResponse;
import com.anush.hamrospace.listing.dto.response.ListingImageResponse;
import com.anush.hamrospace.listing.entity.Listing;

public interface ListingImageService {

    ListingImagePresignResponse generatePresignUrls(UUID listingId, ListingImagePresignRequest request);

    ListingImageResponse syncListingImages(UUID listingId, ListingImageSyncRequest request);

    List<String> syncImagesForListing(Listing listing, List<String> orderedObjectKeys);

    void deleteObjectsFromStorage(List<String> objectKeys);
}