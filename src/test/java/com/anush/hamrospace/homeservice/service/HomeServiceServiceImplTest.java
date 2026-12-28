package com.anush.hamrospace.homeservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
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
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.storage.dto.request.PresignedUploadRequest;
import com.anush.hamrospace.common.storage.dto.response.PresignedUploadResponse;
import com.anush.hamrospace.common.storage.service.PresignStorageService;
import com.anush.hamrospace.common.storage.service.StorageService;
import com.anush.hamrospace.common.storage.util.StoragePathBuilder;
import com.anush.hamrospace.core.exception.base.AppException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.homeservice.dto.response.HomeServiceResponse;
import com.anush.hamrospace.homeservice.entity.HomeService;
import com.anush.hamrospace.homeservice.entity.HomeServiceStatus;
import com.anush.hamrospace.homeservice.entity.ServiceCategory;
import com.anush.hamrospace.homeservice.repository.HomeServiceRepository;
import com.anush.hamrospace.homeservice.repository.ServiceCategoryRepository;
import com.anush.hamrospace.homeservice.service.impl.HomeServiceServiceImpl;
import com.anush.hamrospace.listing.util.SpatialUtils;
import com.anush.hamrospace.notification.service.NotificationService;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class HomeServiceServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID SERVICE_ID = UUID.randomUUID();
    private static final String FOLDER = "home-services/" + SERVICE_ID + "/photo";
    private static final String NEW_KEY = FOLDER + "/new.jpg";
    private static final String OLD_KEY = FOLDER + "/old.jpg";

    @Mock
    private HomeServiceRepository repo;
    @Mock
    private ServiceCategoryRepository categoryRepo;
    @Mock
    private SpatialUtils spatialUtils;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private StorageService storageService;
    @Mock
    private PresignStorageService presignStorageService;

    @Spy
    private StoragePathBuilder storagePathBuilder = new StoragePathBuilder();

    @InjectMocks
    private HomeServiceServiceImpl service;

    @BeforeEach
    void setUp() {
        authenticate(USER_ID);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void generateImageUploadUrlUsesOwnedServiceFolder() {
        when(repo.findByIdAndDeletedAtIsNull(SERVICE_ID)).thenReturn(Optional.of(ownedService()));
        PresignedUploadResponse upload = new PresignedUploadResponse(
                "https://upload.example.com", NEW_KEY, "https://cdn.example.com/" + NEW_KEY, 300);
        when(presignStorageService.presignUpload(any(PresignedUploadRequest.class), eq(FOLDER))).thenReturn(upload);

        PresignedUploadResponse result = service.generateImageUploadUrl(
                SERVICE_ID, new PresignedUploadRequest("new.jpg", "image/jpeg", 1024L));

        assertThat(result).isEqualTo(upload);
        verify(presignStorageService).presignUpload(any(PresignedUploadRequest.class), eq(FOLDER));
    }

    @Test
    void confirmImageUploadRejectsObjectKeyOutsideServiceFolder() {
        when(repo.findByIdAndDeletedAtIsNull(SERVICE_ID)).thenReturn(Optional.of(ownedService()));

        assertThatThrownBy(() -> service.confirmImageUpload(SERVICE_ID, "listings/other.jpg"))
                .isInstanceOf(BadRequestException.class);

        verify(presignStorageService, never()).objectExists(any());
        verify(repo, never()).save(any());
    }

    @Test
    void confirmImageUploadStoresKeyAndRemovesOldOwnedImage() {
        HomeService hs = ownedService();
        hs.setPhotoUrl(OLD_KEY);
        when(repo.findByIdAndDeletedAtIsNull(SERVICE_ID)).thenReturn(Optional.of(hs));
        when(presignStorageService.objectExists(NEW_KEY)).thenReturn(true);
        when(repo.save(hs)).thenReturn(hs);
        when(storageService.getFullUrl(eq(NEW_KEY), isNull())).thenReturn("https://cdn.example.com/" + NEW_KEY);

        HomeServiceResponse result = service.confirmImageUpload(SERVICE_ID, NEW_KEY);

        assertThat(hs.getPhotoUrl()).isEqualTo(NEW_KEY);
        assertThat(result.photoUrl()).isEqualTo("https://cdn.example.com/" + NEW_KEY);
        verify(presignStorageService).deleteObject(OLD_KEY);
    }

    @Test
    void removeImageClearsKeyAndDeletesOwnedObject() {
        HomeService hs = ownedService();
        hs.setPhotoUrl(OLD_KEY);
        when(repo.findByIdAndDeletedAtIsNull(SERVICE_ID)).thenReturn(Optional.of(hs));
        when(repo.save(hs)).thenReturn(hs);

        HomeServiceResponse result = service.removeImage(SERVICE_ID);

        assertThat(hs.getPhotoUrl()).isNull();
        assertThat(result.photoUrl()).isNull();
        verify(presignStorageService).deleteObject(OLD_KEY);
    }

    @Test
    void getPublicByIdHidesPendingAndRejectedProviders() {
        HomeService pending = ownedService();
        pending.setApprovalStatus(HomeServiceStatus.PENDING);
        HomeService rejected = ownedService();
        rejected.setApprovalStatus(HomeServiceStatus.REJECTED);
        when(repo.findByIdAndDeletedAtIsNull(SERVICE_ID))
                .thenReturn(Optional.of(pending), Optional.of(rejected));

        assertThatThrownBy(() -> service.getPublicById(SERVICE_ID, null, null))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Home service not found");
        assertThatThrownBy(() -> service.getPublicById(SERVICE_ID, null, null))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Home service not found");
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void searchPublicUsesPostgisDistanceProjectionWithoutJavaSorting() {
        HomeService hs = ownedService();
        hs.setPhotoUrl(OLD_KEY);
        Pageable pageable = PageRequest.of(0, 10);
        when(repo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(hs), pageable, 1));
        when(storageService.getFullUrl(eq(OLD_KEY), isNull())).thenReturn("https://cdn.example.com/" + OLD_KEY);

        HomeServiceRepository.HomeServiceDistanceProjection distance =
                mock(HomeServiceRepository.HomeServiceDistanceProjection.class);
        when(distance.getId()).thenReturn(SERVICE_ID);
        when(distance.getDistanceKm()).thenReturn(2.5);
        when(repo.findDistanceKmByIds(List.of(SERVICE_ID), 27.7, 85.3)).thenReturn(List.of(distance));

        PaginationRequest pagination = new PaginationRequest();
        PageResponse<HomeServiceResponse> result = service.searchPublic(
                null, null, null, 27.7, 85.3, 5.0, pagination);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).distanceKm()).isEqualTo(2.5);
        assertThat(result.getContent().get(0).photoUrl()).isEqualTo("https://cdn.example.com/" + OLD_KEY);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(repo).findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getSort().isUnsorted()).isTrue();
        verify(repo).findDistanceKmByIds(List.of(SERVICE_ID), 27.7, 85.3);
    }

    private static HomeService ownedService() {
        User owner = new User();
        owner.setId(USER_ID);

        ServiceCategory category = new ServiceCategory();
        category.setId(UUID.randomUUID());
        category.setName("Cleaning");
        category.setIconKey("cleaning");
        category.setActive(true);

        HomeService hs = new HomeService();
        hs.setId(SERVICE_ID);
        hs.setOwner(owner);
        hs.setCategory(category);
        hs.setName("Home cleaning");
        hs.setApprovalStatus(HomeServiceStatus.APPROVED);
        hs.setActive(true);
        return hs;
    }

    private static void authenticate(UUID userId) {
        UserPrincipal principal = new UserPrincipal(
                userId, userId + "@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
