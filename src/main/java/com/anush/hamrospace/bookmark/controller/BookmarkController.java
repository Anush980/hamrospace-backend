package com.anush.hamrospace.bookmark.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.bookmark.service.BookmarkService;
import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.response.ListingSummaryResponse;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.BOOKMARK)
public class BookmarkController {

    private final BookmarkService bookmarkService;

    @GetMapping
    @Operation(summary = "Get my saved listings")
    public ApiResponse<PageResponse<ListingSummaryResponse>> getMyBookmarks(
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Saved listings fetched successfully",
                bookmarkService.getMyBookmarks(paginationRequest));
    }

    @GetMapping("/ids")
    @Operation(summary = "Get the IDs of my saved listings")
    public ApiResponse<List<UUID>> getMyBookmarkIds() {
        return ApiResponse.ok("Saved listing IDs fetched successfully",
                bookmarkService.getMyBookmarkIds());
    }

    @PostMapping("/{listingId}")
    @Operation(summary = "Save a listing")
    public ApiResponse<Void> addBookmark(@PathVariable("listingId") UUID listingId) {
        bookmarkService.addBookmark(listingId);
        return ApiResponse.ok("Listing saved successfully");
    }

    @DeleteMapping("/{listingId}")
    @Operation(summary = "Remove a saved listing")
    public ApiResponse<Void> removeBookmark(@PathVariable("listingId") UUID listingId) {
        bookmarkService.removeBookmark(listingId);
        return ApiResponse.ok("Listing removed from saved");
    }
}
