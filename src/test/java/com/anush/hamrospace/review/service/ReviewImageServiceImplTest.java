package com.anush.hamrospace.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.repository.BookingRepository;
import com.anush.hamrospace.common.storage.dto.request.PresignedUploadRequest;
import com.anush.hamrospace.common.storage.dto.response.PresignedUploadResponse;
import com.anush.hamrospace.common.storage.service.PresignStorageService;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.review.dto.request.ReviewImagePresignRequest;
import com.anush.hamrospace.review.dto.response.ReviewImagePresignResponse;
import com.anush.hamrospace.review.entity.Review;
import com.anush.hamrospace.review.entity.ReviewImage;
import com.anush.hamrospace.review.repository.ReviewRepository;
import com.anush.hamrospace.review.service.impl.ReviewImageServiceImpl;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;

@ExtendWith(MockitoExtension.class)
class ReviewImageServiceImplTest {

    private static final UUID GUEST_ID = UUID.randomUUID();
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final String PUBLIC_BASE_URL = "https://cdn.example.com";

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private ReviewRepository reviewRepository;
    @Mock
    private PresignStorageService storageService;

    @InjectMocks
    private ReviewImageServiceImpl service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "publicBaseUrl", PUBLIC_BASE_URL);
        authenticate(GUEST_ID);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void generatePresignUrlsReturnsUploadAndPublicUrlsForCompletedBooking() {
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(completedBooking()));
        when(reviewRepository.existsByBookingId(BOOKING_ID)).thenReturn(false);
        PresignedUploadResponse upload = new PresignedUploadResponse(
                "https://upload.example.com", "reviews/" + BOOKING_ID + "/a.jpg",
                "https://cdn.example.com/reviews/" + BOOKING_ID + "/a.jpg", 300);
        when(storageService.presignUpload(any(PresignedUploadRequest.class), eq("reviews/" + BOOKING_ID)))
                .thenReturn(upload);

        ReviewImagePresignResponse response = service.generatePresignUrls(BOOKING_ID,
                presignRequest(new ReviewImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L)));

        assertThat(response.files()).hasSize(1);
        assertThat(response.files().get(0).objectKey()).isEqualTo("reviews/" + BOOKING_ID + "/a.jpg");
        assertThat(response.files().get(0).uploadUrl()).isEqualTo("https://upload.example.com");
        assertThat(response.files().get(0).publicUrl()).isEqualTo(upload.publicUrl());

        ArgumentCaptor<PresignedUploadRequest> captor = ArgumentCaptor.forClass(PresignedUploadRequest.class);
        verify(storageService).presignUpload(captor.capture(), eq("reviews/" + BOOKING_ID));
        assertThat(captor.getValue().fileName()).isEqualTo("a.jpg");
        assertThat(captor.getValue().contentType()).isEqualTo("image/jpeg");
        assertThat(captor.getValue().size()).isEqualTo(1024L);
    }

    @Test
    void generatePresignUrlsRejectsCheckedInBooking() {
        Booking booking = completedBooking();
        booking.setStatus(BookingStatus.CHECKED_IN);
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.generatePresignUrls(BOOKING_ID,
                presignRequest(new ReviewImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("completed");
        verify(storageService, never()).presignUpload(any(), any());
    }

    @Test
    void generatePresignUrlsRejectsBookingOfAnotherGuest() {
        Booking booking = completedBooking();
        booking.getGuest().setId(UUID.randomUUID());
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generatePresignUrls(BOOKING_ID,
                presignRequest(new ReviewImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void generatePresignUrlsRejectsAlreadyReviewedBooking() {
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(completedBooking()));
        when(reviewRepository.existsByBookingId(BOOKING_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.generatePresignUrls(BOOKING_ID,
                presignRequest(new ReviewImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
        verify(storageService, never()).presignUpload(any(), any());
    }

    @Test
    void generatePresignUrlsRejectsMoreThanThreeFiles() {
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(completedBooking()));
        when(reviewRepository.existsByBookingId(BOOKING_ID)).thenReturn(false);

        ReviewImagePresignRequest request = new ReviewImagePresignRequest(List.of(
                file("a.jpg"), file("b.jpg"), file("c.jpg"), file("d.jpg")));

        assertThatThrownBy(() -> service.generatePresignUrls(BOOKING_ID, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("at most 3");
        verify(storageService, never()).presignUpload(any(), any());
    }

    @Test
    void validateAndAttachImagesStoresKeysInOrder() {
        Review review = review();
        String firstKey = "reviews/" + BOOKING_ID + "/a.jpg";
        String secondKey = "reviews/" + BOOKING_ID + "/b.png";
        when(storageService.objectExists(firstKey)).thenReturn(true);
        when(storageService.objectExists(secondKey)).thenReturn(true);

        service.validateAndAttachImages(review, List.of(firstKey, secondKey));

        assertThat(review.getImages()).hasSize(2);
        assertThat(review.getImages().get(0).getObjectKey()).isEqualTo(firstKey);
        assertThat(review.getImages().get(0).getDisplayOrder()).isZero();
        assertThat(review.getImages().get(1).getObjectKey()).isEqualTo(secondKey);
        assertThat(review.getImages().get(1).getDisplayOrder()).isEqualTo(1);
        assertThat(review.getImages().get(0).getReview()).isSameAs(review);
    }

    @Test
    void validateAndAttachImagesRejectsKeyFromAnotherBooking() {
        Review review = review();
        String foreignKey = "reviews/" + UUID.randomUUID() + "/a.jpg";

        assertThatThrownBy(() -> service.validateAndAttachImages(review, List.of(foreignKey)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("does not belong");
        assertThat(review.getImages()).isEmpty();
    }

    @Test
    void validateAndAttachImagesRejectsMissingStorageObject() {
        Review review = review();
        String key = "reviews/" + BOOKING_ID + "/missing.jpg";
        when(storageService.objectExists(key)).thenReturn(false);

        assertThatThrownBy(() -> service.validateAndAttachImages(review, List.of(key)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not found in storage");
        assertThat(review.getImages()).isEmpty();
    }

    @Test
    void validateAndAttachImagesRejectsDuplicateKeys() {
        Review review = review();
        String key = "reviews/" + BOOKING_ID + "/a.jpg";
        when(storageService.objectExists(key)).thenReturn(true);

        assertThatThrownBy(() -> service.validateAndAttachImages(review, List.of(key, key)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Duplicate");
    }

    @Test
    void toPublicUrlsMapsImagesInDisplayOrder() {
        Review review = review();
        ReviewImage first = new ReviewImage();
        first.setObjectKey("reviews/" + BOOKING_ID + "/a.jpg");
        first.setDisplayOrder(1);
        ReviewImage second = new ReviewImage();
        second.setObjectKey("reviews/" + BOOKING_ID + "/b.png");
        second.setDisplayOrder(0);
        review.addImage(second);
        review.addImage(first);

        List<String> urls = service.toPublicUrls(review);

        assertThat(urls).containsExactly(
                PUBLIC_BASE_URL + "/reviews/" + BOOKING_ID + "/b.png",
                PUBLIC_BASE_URL + "/reviews/" + BOOKING_ID + "/a.jpg");
    }

    private static ReviewImagePresignRequest presignRequest(ReviewImagePresignRequest.FileItem file) {
        return new ReviewImagePresignRequest(List.of(file));
    }

    private static ReviewImagePresignRequest.FileItem file(String name) {
        return new ReviewImagePresignRequest.FileItem(name, "image/jpeg", 1024L);
    }

    private static Booking completedBooking() {
        User guest = new User();
        guest.setId(GUEST_ID);

        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setStatus(BookingStatus.COMPLETED);
        booking.setGuest(guest);
        return booking;
    }

    private static Review review() {
        Review review = new Review();
        review.setBooking(completedBooking());
        return review;
    }

    private static void authenticate(UUID userId) {
        UserPrincipal principal = new UserPrincipal(
                userId, userId + "@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
