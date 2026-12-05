package com.anush.hamrospace.bookmark.service;

import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.response.ListingSummaryResponse;

public interface BookmarkService {

    PageResponse<ListingSummaryResponse> getMyBookmarks(PaginationRequest paginationRequest);

    List<UUID> getMyBookmarkIds();

    void addBookmark(UUID listingId);

    void removeBookmark(UUID listingId);
}
