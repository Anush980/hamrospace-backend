package com.anush.hamrospace.bookmark.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.bookmark.entity.Bookmark;
import com.anush.hamrospace.bookmark.repository.BookmarkRepository;
import com.anush.hamrospace.bookmark.service.impl.BookmarkServiceImpl;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.dto.response.ListingSummaryResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.mapper.ListingMapper;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class BookmarkServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID LISTING_ID = UUID.randomUUID();

    @Mock
    private BookmarkRepository bookmarkRepository;
    @Mock
    private ListingRepository listingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ListingMapper listingMapper;

    private BookmarkServiceImpl service;

    @BeforeEach
    void setUp() {
        authenticate(USER_ID);
        service = new BookmarkServiceImpl(bookmarkRepository, listingRepository, userRepository, listingMapper);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void addBookmarkCreatesANewSavedRow() {
        Listing listing = new Listing();
        User user = new User();
        user.setId(USER_ID);

        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));
        when(bookmarkRepository.findByUserIdAndListingId(USER_ID, LISTING_ID)).thenReturn(Optional.empty());
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        service.addBookmark(LISTING_ID);

        ArgumentCaptor<Bookmark> captor = ArgumentCaptor.forClass(Bookmark.class);
        verify(bookmarkRepository).save(captor.capture());
        Bookmark saved = captor.getValue();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getListing()).isSameAs(listing);
        assertThat(saved.isDeleted()).isFalse();
    }

    @Test
    void addBookmarkRestoresASoftDeletedRow() {
        Listing listing = new Listing();
        User user = new User();
        Bookmark bookmark = new Bookmark();
        bookmark.setId(UUID.randomUUID());
        bookmark.softDelete();

        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));
        when(bookmarkRepository.findByUserIdAndListingId(USER_ID, LISTING_ID)).thenReturn(Optional.of(bookmark));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        service.addBookmark(LISTING_ID);

        assertThat(bookmark.getUser()).isSameAs(user);
        assertThat(bookmark.getListing()).isSameAs(listing);
        assertThat(bookmark.isDeleted()).isFalse();
        verify(bookmarkRepository).save(bookmark);
    }

    @Test
    void addBookmarkIsIdempotentWhenAlreadySaved() {
        Bookmark bookmark = new Bookmark();
        bookmark.setId(UUID.randomUUID());

        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(new Listing()));
        when(bookmarkRepository.findByUserIdAndListingId(USER_ID, LISTING_ID))
                .thenReturn(Optional.of(bookmark));

        service.addBookmark(LISTING_ID);

        verify(bookmarkRepository, never()).save(any());
        verify(userRepository, never()).findById(any());
    }

    @Test
    void removeBookmarkSoftDeletesTheSavedRow() {
        Bookmark bookmark = new Bookmark();

        when(bookmarkRepository.findByUserIdAndListingIdAndDeletedAtIsNull(USER_ID, LISTING_ID))
                .thenReturn(Optional.of(bookmark));

        service.removeBookmark(LISTING_ID);

        assertThat(bookmark.isDeleted()).isTrue();
        verify(bookmarkRepository).save(bookmark);
    }

    @Test
    void getMyBookmarksMapsSavedListingsInPageOrder() {
        Bookmark bookmark = new Bookmark();
        Listing listing = new Listing();
        bookmark.setListing(listing);
        ListingSummaryResponse summary = new ListingSummaryResponse(
                LISTING_ID, "Sunny flat", "sunny-flat", null, null, null, null, null,
                null, List.of(), "Lazimpat", null, true, true, null, 0, null, null, true, false, null);

        PaginationRequest request = new PaginationRequest();
        request.setPageNumber(0);
        request.setPageSize(5);

        when(bookmarkRepository.findByUserIdAndDeletedAtIsNull(eq(USER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(bookmark)));
        when(listingMapper.toSummaryResponse(listing)).thenReturn(summary);

        PageResponse<ListingSummaryResponse> response = service.getMyBookmarks(request);

        assertThat(response.getContent()).containsExactly(summary);
        assertThat(response.getPage()).isZero();
        assertThat(response.getSize()).isEqualTo(1);
    }

    @Test
    void getMyBookmarkIdsReturnsRowsForTheCurrentUser() {
        when(bookmarkRepository.findListingIdsByUserId(USER_ID)).thenReturn(List.of(LISTING_ID));

        assertThat(service.getMyBookmarkIds()).containsExactly(LISTING_ID);
    }

    private static void authenticate(UUID userId) {
        UserPrincipal principal = new UserPrincipal(
                userId, userId + "@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
