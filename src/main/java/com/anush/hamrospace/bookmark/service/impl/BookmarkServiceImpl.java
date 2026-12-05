package com.anush.hamrospace.bookmark.service.impl;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.bookmark.entity.Bookmark;
import com.anush.hamrospace.bookmark.repository.BookmarkRepository;
import com.anush.hamrospace.bookmark.service.BookmarkService;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.listing.dto.response.ListingSummaryResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.mapper.ListingMapper;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class BookmarkServiceImpl implements BookmarkService {

    private static final int MAX_PAGE_SIZE = 50;

    private final BookmarkRepository bookmarkRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;
    private final ListingMapper listingMapper;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ListingSummaryResponse> getMyBookmarks(PaginationRequest paginationRequest) {
        UUID userId = SecurityUtil.getCurrentUserId();
        Pageable pageable = pageable(paginationRequest);
        Page<Bookmark> bookmarks = bookmarkRepository.findByUserIdAndDeletedAtIsNull(userId, pageable);

        return PageResponse.from(bookmarks,
                bookmark -> listingMapper.toSummaryResponse(bookmark.getListing()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> getMyBookmarkIds() {
        return bookmarkRepository.findListingIdsByUserId(SecurityUtil.getCurrentUserId());
    }

    @Override
    public void addBookmark(UUID listingId) {
        UUID userId = SecurityUtil.getCurrentUserId();
        Listing listing = listingRepository.findByIdAndDeletedAtIsNull(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        Bookmark bookmark = bookmarkRepository.findByUserIdAndListingId(userId, listingId)
                .orElseGet(Bookmark::new);

        if (!bookmark.isDeleted() && bookmark.getId() != null) {
            return;
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        bookmark.setUser(user);
        bookmark.setListing(listing);
        bookmark.setDeletedAt(null);
        bookmarkRepository.save(bookmark);
    }

    @Override
    public void removeBookmark(UUID listingId) {
        UUID userId = SecurityUtil.getCurrentUserId();
        bookmarkRepository.findByUserIdAndListingIdAndDeletedAtIsNull(userId, listingId)
                .ifPresent(bookmark -> {
                    bookmark.softDelete();
                    bookmarkRepository.save(bookmark);
                });
    }

    private Pageable pageable(PaginationRequest request) {
        int page = request == null || request.getPageNumber() == null || request.getPageNumber() < 0
                ? 0
                : request.getPageNumber();
        int size = request == null || request.getPageSize() == null || request.getPageSize() < 1
                ? 10
                : Math.min(request.getPageSize(), MAX_PAGE_SIZE);

        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt"));
    }
}
