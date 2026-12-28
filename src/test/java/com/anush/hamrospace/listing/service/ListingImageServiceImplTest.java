package com.anush.hamrospace.listing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.anush.hamrospace.common.storage.dto.request.PresignedUploadRequest;
import com.anush.hamrospace.common.storage.dto.response.PresignedUploadResponse;
import com.anush.hamrospace.common.storage.service.PresignStorageService;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.exception.http.UnauthorizedAccessException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.dto.request.ListingImagePresignRequest;
import com.anush.hamrospace.listing.dto.request.ListingImageSyncRequest;
import com.anush.hamrospace.listing.dto.response.ListingImagePresignResponse;
import com.anush.hamrospace.listing.dto.response.ListingImageResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingImage;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.service.impl.ListingImageServiceImpl;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;

@ExtendWith(MockitoExtension.class)
class ListingImageServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID OTHER_USER_ID = UUID.randomUUID();
    private static final UUID LISTING_ID = UUID.randomUUID();
    private static final String PUBLIC_BASE_URL = "https://cdn.example.com";
    private static final String KEY_A = "listings/" + LISTING_ID + "/a.jpg";
    private static final String KEY_B = "listings/" + LISTING_ID + "/b.jpg";
    private static final String KEY_C = "listings/" + LISTING_ID + "/c.jpg";

    @Mock
    private ListingRepository listingRepository;
    @Mock
    private PresignStorageService storageService;

    @InjectMocks
    private ListingImageServiceImpl service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "publicBaseUrl", PUBLIC_BASE_URL);
        authenticate(USER_ID);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    // ── generatePresignUrls ───────────────────────────────────────────────────

    @Test
    void generatePresignUrlsReturnsUploadAndPublicUrlsForEveryFile() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(ownedListing()));
        when(storageService.presignUpload(any(PresignedUploadRequest.class), anyString()))
                .thenAnswer(invocation -> {
                    PresignedUploadRequest request = invocation.getArgument(0);
                    String key = "listings/" + LISTING_ID + "/" + request.fileName();
                    return new PresignedUploadResponse("https://upload.example.com/" + request.fileName(),
                            key, null, 300);
                });

        ListingImagePresignResponse response = service.generatePresignUrls(LISTING_ID, presignRequest(
                new ListingImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L),
                new ListingImagePresignRequest.FileItem("b.png", "image/png", 2048L)));

        assertThat(response.files()).hasSize(2);
        assertThat(response.files().get(0).fileName()).isEqualTo("a.jpg");
        assertThat(response.files().get(0).objectKey()).isEqualTo(KEY_A);
        assertThat(response.files().get(0).uploadUrl()).isEqualTo("https://upload.example.com/a.jpg");
        assertThat(response.files().get(0).publicUrl()).isEqualTo(PUBLIC_BASE_URL + "/" + KEY_A);
        assertThat(response.files().get(1).objectKey()).isEqualTo("listings/" + LISTING_ID + "/b.png");
        assertThat(response.files().get(1).publicUrl())
                .isEqualTo(PUBLIC_BASE_URL + "/listings/" + LISTING_ID + "/b.png");

        ArgumentCaptor<PresignedUploadRequest> requestCaptor = ArgumentCaptor.forClass(PresignedUploadRequest.class);
        verify(storageService, org.mockito.Mockito.times(2))
                .presignUpload(requestCaptor.capture(), eq("listings/" + LISTING_ID));
        assertThat(requestCaptor.getAllValues().get(0).contentType()).isEqualTo("image/jpeg");
        assertThat(requestCaptor.getAllValues().get(1).size()).isEqualTo(2048L);
    }

    @Test
    void generatePresignUrlsWithoutBaseUrlReturnsNullPublicUrls() {
        ReflectionTestUtils.setField(service, "publicBaseUrl", "");
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(ownedListing()));
        when(storageService.presignUpload(any(PresignedUploadRequest.class), anyString()))
                .thenReturn(new PresignedUploadResponse("https://upload.example.com/a.jpg", KEY_A, null, 300));

        ListingImagePresignResponse response = service.generatePresignUrls(LISTING_ID,
                presignRequest(new ListingImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L)));

        assertThat(response.files().get(0).uploadUrl()).isEqualTo("https://upload.example.com/a.jpg");
        assertThat(response.files().get(0).publicUrl()).isNull();
    }

    @Test
    void generatePresignUrlsRejectsMissingListing() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generatePresignUrls(LISTING_ID,
                presignRequest(new ListingImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L))))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(storageService, never()).presignUpload(any(), anyString());
    }

    @Test
    void generatePresignUrlsRejectsNonHost() {
        authenticate(OTHER_USER_ID);
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(ownedListing()));

        assertThatThrownBy(() -> service.generatePresignUrls(LISTING_ID,
                presignRequest(new ListingImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L))))
                .isInstanceOf(UnauthorizedAccessException.class);
        verify(storageService, never()).presignUpload(any(), anyString());
    }

    @Test
    void generatePresignUrlsRejectsEmptyFileList() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(ownedListing()));

        assertThatThrownBy(() -> service.generatePresignUrls(LISTING_ID, new ListingImagePresignRequest(List.of())))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("At least one file");
        verify(storageService, never()).presignUpload(any(), anyString());
    }

    @Test
    void generatePresignUrlsRejectsMoreThanTenFiles() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(ownedListing()));
        List<ListingImagePresignRequest.FileItem> files = IntStream.range(0, 11)
                .mapToObj(i -> new ListingImagePresignRequest.FileItem("file" + i + ".jpg", "image/jpeg", 1024L))
                .toList();

        assertThatThrownBy(() -> service.generatePresignUrls(LISTING_ID, new ListingImagePresignRequest(files)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("more than 10 files");
        verify(storageService, never()).presignUpload(any(), anyString());
    }

    @Test
    void generatePresignUrlsRejectsFileLargerThanFiveMegabytes() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(ownedListing()));

        assertThatThrownBy(() -> service.generatePresignUrls(LISTING_ID,
                presignRequest(new ListingImagePresignRequest.FileItem("big.jpg", "image/jpeg",
                        5L * 1024 * 1024 + 1))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("exceeds maximum allowed size");
        verify(storageService, never()).presignUpload(any(), anyString());
    }

    // ── syncListingImages: adding images ──────────────────────────────────────

    @Test
    void syncListingImagesChecksStorageBeforeAddingNewImageAndReturnsOrderedGallery() {
        Listing listing = ownedListing(image(KEY_A, 0));
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));
        when(storageService.objectExists(KEY_B)).thenReturn(true);

        ListingImageResponse response = service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(KEY_B, KEY_A)));

        verify(storageService).objectExists(KEY_B);
        verify(storageService, never()).objectExists(KEY_A);
        verify(listingRepository).save(listing);

        assertThat(response.coverImageUrl()).isEqualTo(PUBLIC_BASE_URL + "/" + KEY_B);
        assertThat(response.listingImages()).extracting(ListingImageResponse.ListingImageDto::objectKey)
                .containsExactly(KEY_B, KEY_A);
        assertThat(response.listingImages()).extracting(ListingImageResponse.ListingImageDto::displayOrder)
                .containsExactly(0, 1);
        assertThat(response.listingImages().get(0).altText())
                .isEqualTo("Sunny Apartment at Kathmandu - Cover Photo");
        assertThat(response.listingImages().get(1).altText())
                .isEqualTo("Sunny Apartment at Kathmandu - Photo 2");
        assertThat(response.listingImages()).allSatisfy(dto -> assertThat(dto.publicUrl())
                .isEqualTo(PUBLIC_BASE_URL + "/" + dto.objectKey()));
        assertThat(listing.getCoverImageObjectKey()).isEqualTo(KEY_B);
    }

    // ── syncListingImages: reordering ─────────────────────────────────────────

    @Test
    void syncListingImagesReordersExistingImagesAndRebuildsAltTextAndCover() {
        Listing listing = ownedListing(image(KEY_A, 0), image(KEY_B, 1), image(KEY_C, 2));
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));

        ListingImageResponse response = service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(KEY_C, KEY_A, KEY_B)));

        assertThat(response.listingImages()).extracting(ListingImageResponse.ListingImageDto::objectKey)
                .containsExactly(KEY_C, KEY_A, KEY_B);
        assertThat(response.listingImages()).extracting(ListingImageResponse.ListingImageDto::displayOrder)
                .containsExactly(0, 1, 2);
        assertThat(response.coverImageUrl()).isEqualTo(PUBLIC_BASE_URL + "/" + KEY_C);
        assertThat(response.listingImages().get(0).altText())
                .isEqualTo("Sunny Apartment at Kathmandu - Cover Photo");
        assertThat(response.listingImages().get(1).altText())
                .isEqualTo("Sunny Apartment at Kathmandu - Photo 2");
        assertThat(response.listingImages().get(2).altText())
                .isEqualTo("Sunny Apartment at Kathmandu - Photo 3");
        assertThat(listing.getImages()).extracting(ListingImage::getObjectKey)
                .containsExactly(KEY_C, KEY_A, KEY_B);
        assertThat(listing.getImages()).extracting(ListingImage::getDisplayOrder).containsExactly(0, 1, 2);

        verify(storageService, never()).objectExists(anyString());
        verify(storageService, never()).deleteObject(anyString());
        verify(listingRepository).save(listing);
    }

    // ── syncListingImages: deleting ───────────────────────────────────────────

    @Test
    void syncListingImagesRemovesOmittedImagesAndDeletesTheirStorageObjects() {
        Listing listing = ownedListing(image(KEY_A, 0), image(KEY_B, 1), image(KEY_C, 2));
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));

        ListingImageResponse response = service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(KEY_A, KEY_C)));

        assertThat(response.listingImages()).extracting(ListingImageResponse.ListingImageDto::objectKey)
                .containsExactly(KEY_A, KEY_C);
        assertThat(response.listingImages()).extracting(ListingImageResponse.ListingImageDto::displayOrder)
                .containsExactly(0, 1);
        assertThat(response.coverImageUrl()).isEqualTo(PUBLIC_BASE_URL + "/" + KEY_A);
        assertThat(listing.getImages()).extracting(ListingImage::getObjectKey).containsExactly(KEY_A, KEY_C);

        verify(storageService).deleteObject(KEY_B);
        verify(storageService, never()).deleteObject(KEY_A);
        verify(storageService, never()).deleteObject(KEY_C);
        verify(listingRepository).save(listing);
    }

    @Test
    void syncListingImagesWithEmptyListRemovesAllImagesAndClearsCover() {
        Listing listing = ownedListing(image(KEY_A, 0), image(KEY_B, 1));
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));

        ListingImageResponse response = service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of()));

        assertThat(response.listingImages()).isEmpty();
        assertThat(response.coverImageUrl()).isNull();
        assertThat(listing.getImages()).isEmpty();
        verify(storageService).deleteObject(KEY_A);
        verify(storageService).deleteObject(KEY_B);
        verify(listingRepository).save(listing);
    }

    @Test
    void storageDeletionIsDeferredUntilTransactionCommit() {
        Listing listing = ownedListing(image(KEY_A, 0));
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));
        TransactionSynchronizationManager.initSynchronization();

        service.syncListingImages(LISTING_ID, new ListingImageSyncRequest(List.of()));

        verify(storageService, never()).deleteObject(anyString());
        List<TransactionSynchronization> synchronizations = new ArrayList<>(
                TransactionSynchronizationManager.getSynchronizations());
        assertThat(synchronizations).hasSize(1);
        synchronizations.get(0).afterCommit();
        verify(storageService).deleteObject(KEY_A);
    }

    // ── syncListingImages: validation and authorization ───────────────────────

    @Test
    void syncListingImagesRejectsMoreThanTenImages() {
        Listing listing = ownedListing();
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));
        List<String> keys = IntStream.range(0, 11)
                .mapToObj(i -> "listings/" + LISTING_ID + "/image-" + i + ".jpg")
                .toList();

        assertThatThrownBy(() -> service.syncListingImages(LISTING_ID, new ListingImageSyncRequest(keys)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("more than 10 images");
        verify(listingRepository, never()).save(any());
        verify(storageService, never()).deleteObject(anyString());
    }

    @Test
    void syncListingImagesRejectsBlankObjectKey() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(ownedListing()));

        assertThatThrownBy(() -> service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(KEY_A, "  "))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("must not be blank");
        verify(listingRepository, never()).save(any());
    }

    @Test
    void syncListingImagesRejectsDuplicateObjectKeys() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(ownedListing()));

        assertThatThrownBy(() -> service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(KEY_A, KEY_A))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Duplicate object key");
        verify(listingRepository, never()).save(any());
    }

    @Test
    void syncListingImagesRejectsKeyThatIsNotPresentInStorage() {
        Listing listing = ownedListing();
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));
        when(storageService.objectExists(KEY_A)).thenReturn(false);

        assertThatThrownBy(() -> service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(KEY_A))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not found in storage");
        verify(listingRepository, never()).save(any());
        verify(storageService, never()).deleteObject(anyString());
    }

    @Test
    void syncListingImagesRejectsMissingListing() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(KEY_A))))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(listingRepository, never()).save(any());
    }

    @Test
    void syncListingImagesRejectsNonHost() {
        authenticate(OTHER_USER_ID);
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(ownedListing()));

        assertThatThrownBy(() -> service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(KEY_A))))
                .isInstanceOf(UnauthorizedAccessException.class);
        verify(listingRepository, never()).save(any());
        verify(storageService, never()).objectExists(anyString());
    }

    @Test
    void syncListingImagesRejectsObjectKeyFromAnotherListing() {
        Listing listing = ownedListing();
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));
        String foreignKey = "listings/" + UUID.randomUUID() + "/foreign.jpg";

        assertThatThrownBy(() -> service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(foreignKey))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("does not belong to this listing");
        verify(storageService, never()).objectExists(anyString());
        verify(listingRepository, never()).save(any());
    }

    @Test
    void syncListingImagesRejectsObjectKeyOutsideListingsPrefix() {
        Listing listing = ownedListing();
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing));
        String foreignKey = "users/someone/profile/foreign.jpg";

        assertThatThrownBy(() -> service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(foreignKey))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("does not belong to this listing");
        verify(storageService, never()).objectExists(anyString());
        verify(listingRepository, never()).save(any());
    }

    @Test
    void generatePresignUrlsRejectsSoftDeletedListing() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generatePresignUrls(LISTING_ID, presignRequest(
                new ListingImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L))))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(listingRepository, never()).findById(any());
        verify(storageService, never()).presignUpload(any(), anyString());
    }

    @Test
    void syncListingImagesRejectsSoftDeletedListing() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.syncListingImages(LISTING_ID,
                new ListingImageSyncRequest(List.of(KEY_A))))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(listingRepository, never()).findById(any());
        verify(listingRepository, never()).save(any());
    }

    // ── deleteObjectsFromStorage ──────────────────────────────────────────────

    @Test
    void deleteObjectsFromStorageSkipsBlankKeysAndContinuesAfterFailure() {
        doThrow(new RuntimeException("S3 unavailable")).when(storageService).deleteObject(KEY_B);

        service.deleteObjectsFromStorage(Arrays.asList(null, "", KEY_A, KEY_B, KEY_C));

        verify(storageService).deleteObject(KEY_A);
        verify(storageService).deleteObject(KEY_B);
        verify(storageService).deleteObject(KEY_C);
    }

    @Test
    void deleteObjectsFromStorageDoesNothingForEmptyInput() {
        service.deleteObjectsFromStorage(List.of());
        service.deleteObjectsFromStorage(null);

        verify(storageService, never()).deleteObject(anyString());
    }

    // ── fixtures ──────────────────────────────────────────────────────────────

    private static ListingImagePresignRequest presignRequest(ListingImagePresignRequest.FileItem... files) {
        return new ListingImagePresignRequest(List.of(files));
    }

    private static Listing ownedListing(ListingImage... images) {
        Listing listing = new Listing();
        listing.setId(LISTING_ID);
        User host = new User();
        host.setId(USER_ID);
        host.setEmail(USER_ID + "@example.com");
        listing.setHost(host);
        listing.setTitle("Sunny Apartment");
        listing.setAddress("Kathmandu");
        for (ListingImage image : images) {
            listing.addImage(image);
        }
        return listing;
    }

    private static ListingImage image(String objectKey, int displayOrder) {
        ListingImage image = new ListingImage();
        image.setId(UUID.randomUUID());
        image.setObjectKey(objectKey);
        image.setDisplayOrder(displayOrder);
        image.setAltText("old alt text");
        return image;
    }

    private static void authenticate(UUID userId) {
        UserPrincipal principal = new UserPrincipal(
                userId, userId + "@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
