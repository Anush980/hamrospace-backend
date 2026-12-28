package com.anush.hamrospace.homeservice.service.impl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.locationtech.jts.geom.Point;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.storage.dto.request.PresignedUploadRequest;
import com.anush.hamrospace.common.storage.dto.response.PresignedUploadResponse;
import com.anush.hamrospace.common.storage.service.PresignStorageService;
import com.anush.hamrospace.common.storage.service.StorageService;
import com.anush.hamrospace.common.storage.util.StoragePathBuilder;
import com.anush.hamrospace.core.exception.ErrorCodes;
import com.anush.hamrospace.core.exception.base.AppException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.homeservice.dto.request.HomeServiceRequest;
import com.anush.hamrospace.homeservice.dto.response.HomeServiceResponse;
import com.anush.hamrospace.homeservice.entity.HomeService;
import com.anush.hamrospace.homeservice.entity.HomeServiceStatus;
import com.anush.hamrospace.homeservice.entity.ServiceCategory;
import com.anush.hamrospace.homeservice.repository.HomeServiceRepository;
import com.anush.hamrospace.homeservice.repository.ServiceCategoryRepository;
import com.anush.hamrospace.homeservice.service.HomeServiceService;
import com.anush.hamrospace.homeservice.specification.HomeServiceSpecification;
import com.anush.hamrospace.listing.util.SpatialUtils;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.service.NotificationService;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class HomeServiceServiceImpl implements HomeServiceService {

    private static final int MAX_PAGE_SIZE = 50;

    private final HomeServiceRepository repo;
    private final ServiceCategoryRepository categoryRepo;
    private final SpatialUtils spatialUtils;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final StorageService storageService;
    private final PresignStorageService presignStorageService;
    private final StoragePathBuilder storagePathBuilder;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<HomeServiceResponse> searchPublic(UUID categoryId, String city, String q,
            Double lat, Double lng, Double radiusKm, PaginationRequest pagination) {
        Pageable pageable = toPageable(pagination);
        Point centerPoint = (lat != null && lng != null) ? spatialUtils.createPoint(lat, lng) : null;
        Double effectiveRadiusKm = (radiusKm != null && radiusKm > 0) ? radiusKm : null;

        Specification<HomeService> spec = HomeServiceSpecification.buildPublicSpecification(
                categoryId, blankToNull(city), blankToNull(q), centerPoint, effectiveRadiusKm);

        // Filtering, radius and nearest-first ordering are applied by PostGIS in the
        // database. No Java-side sorting or distance calculation is performed here.
        Page<HomeService> page = repo.findAll(spec, pageable);
        Map<UUID, Double> distances = loadDistances(page.getContent(), lat, lng);
        return PageResponse.from(page.map(hs -> toResponse(hs, distances.get(hs.getId()))));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<HomeServiceResponse> searchAdmin(UUID categoryId, Boolean active, String status, String q, PaginationRequest pagination) {
        com.anush.hamrospace.homeservice.entity.HomeServiceStatus st = null;
        if (status != null && !status.isBlank()) {
            try { st = com.anush.hamrospace.homeservice.entity.HomeServiceStatus.valueOf(status.toUpperCase()); }
            catch (Exception ignored) { st = null; }
        }
        Specification<HomeService> spec = HomeServiceSpecification.buildAdminSpecification(categoryId, active, st, blankToNull(q));
        Pageable pageable = toPageable(pagination);
        // keep admin list stable (newest first)
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<HomeService> page = repo.findAll(spec, pageable);
        return PageResponse.from(page, hs -> toResponse(hs, null));
    }

    @Override
    @Transactional(readOnly = true)
    public HomeServiceResponse getPublicById(UUID id, Double lat, Double lng) {
        HomeService hs = repo.findByIdAndDeletedAtIsNull(id)
                .filter(HomeService::isActive)
                .filter(service -> service.getApprovalStatus() == HomeServiceStatus.APPROVED)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Home service not found"));
        if (hs.getCategory() == null || !hs.getCategory().isActive() || hs.getCategory().getDeletedAt() != null) {
            throw new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Home service not found");
        }
        Map<UUID, Double> distances = loadDistances(List.of(hs), lat, lng);
        return toResponse(hs, distances.get(hs.getId()));
    }

    @Override
    @Transactional
    public HomeServiceResponse create(HomeServiceRequest request) {
        ServiceCategory category = categoryRepo.findByIdAndDeletedAtIsNull(request.categoryId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service category not found"));
        HomeService hs = new HomeService();
        apply(hs, request, category);
        hs.setApprovalStatus(HomeServiceStatus.APPROVED);
        return toResponse(repo.save(hs), null);
    }

    @Override
    @Transactional
    public HomeServiceResponse submit(HomeServiceRequest request) {
        UUID userId = SecurityUtil.getCurrentUserId();
        ServiceCategory category = categoryRepo.findByIdAndDeletedAtIsNull(request.categoryId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service category not found"));
        HomeService hs = new HomeService();
        apply(hs, request, category);
        hs.setApprovalStatus(HomeServiceStatus.PENDING);
        hs.setOwner(userRepository.getReferenceById(userId));
        return toResponse(repo.save(hs), null);
    }

    @Override
    @Transactional
    public HomeServiceResponse updateMine(UUID id, HomeServiceRequest request) {
        HomeService hs = findOwnedMine(id);
        ServiceCategory category = categoryRepo.findByIdAndDeletedAtIsNull(request.categoryId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service category not found"));
        apply(hs, request, category);
        if (hs.getApprovalStatus() == HomeServiceStatus.REJECTED) {
            hs.setApprovalStatus(HomeServiceStatus.PENDING);
            hs.setRejectionReason(null);
        }
        return toResponse(repo.save(hs), null);
    }

    @Override
    @Transactional
    public HomeServiceResponse toggleActiveMine(UUID id) {
        HomeService hs = findOwnedMine(id);
        hs.setActive(!hs.isActive());
        return toResponse(repo.save(hs), null);
    }

    @Override
    @Transactional
    public void deleteMine(UUID id) {
        HomeService hs = findOwnedMine(id);
        hs.softDelete();
        repo.save(hs);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<HomeServiceResponse> myServices(PaginationRequest pagination) {
        UUID userId = SecurityUtil.getCurrentUserId();
        Pageable pageable = toPageable(pagination);
        Page<HomeService> page = repo.findMine(userId, pageable);
        return PageResponse.from(page, hs -> toResponse(hs, null));
    }

    @Override
    @Transactional
    public HomeServiceResponse updateApprovalStatus(UUID id, String status, String reason) {
        HomeService hs = repo.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Home service not found"));
        HomeServiceStatus nextStatus;
        try {
            nextStatus = HomeServiceStatus.valueOf(status.toUpperCase());
        } catch (Exception e) {
            throw new AppException(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION_FAILED, "Invalid approval status");
        }
        String trimmedReason = blankToNull(reason);
        hs.setApprovalStatus(nextStatus);
        if (nextStatus == HomeServiceStatus.REJECTED) {
            hs.setRejectionReason(trimmedReason);
        } else if (nextStatus == HomeServiceStatus.APPROVED) {
            hs.setRejectionReason(null);
        }
        HomeService saved = repo.save(hs);
        if (saved.getOwner() != null && (nextStatus == HomeServiceStatus.APPROVED || nextStatus == HomeServiceStatus.REJECTED)) {
            String title = nextStatus == HomeServiceStatus.APPROVED
                    ? "Service request approved"
                    : "Service request rejected";
            String message = nextStatus == HomeServiceStatus.APPROVED
                    ? (trimmedReason != null
                        ? "Your service \"" + saved.getName() + "\" was approved. Note: " + trimmedReason
                        : "Your service \"" + saved.getName() + "\" has been approved and is now live.")
                    : (trimmedReason != null
                        ? "Your service \"" + saved.getName() + "\" was rejected. Reason: " + trimmedReason
                        : "Your service \"" + saved.getName() + "\" was rejected.");
            notificationService.notifyUser(
                    saved.getOwner().getId(),
                    NotificationType.ANNOUNCEMENT,
                    title,
                    message,
                    "HOME_SERVICE",
                    saved.getId());
        }
        return toResponse(saved, null);
    }

    @Override
    @Transactional
    public HomeServiceResponse update(UUID id, HomeServiceRequest request) {
        HomeService hs = repo.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Home service not found"));
        ServiceCategory category = categoryRepo.findByIdAndDeletedAtIsNull(request.categoryId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Service category not found"));
        apply(hs, request, category);
        return toResponse(repo.save(hs), null);
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        HomeService hs = repo.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Home service not found"));
        hs.softDelete();
        repo.save(hs);
    }

    @Override
    @Transactional(readOnly = true)
    public PresignedUploadResponse generateImageUploadUrl(UUID id, PresignedUploadRequest request) {
        HomeService hs = findOwnedMine(id);
        String folderPrefix = storagePathBuilder.homeServiceImagePath(hs.getId());
        return presignStorageService.presignUpload(request, folderPrefix);
    }

    @Override
    @Transactional
    public HomeServiceResponse confirmImageUpload(UUID id, String objectKey) {
        HomeService hs = findOwnedMine(id);
        if (!isOwnedImageKey(hs, objectKey)) {
            throw new BadRequestException("Invalid object key for this home service image");
        }
        if (!presignStorageService.objectExists(objectKey)) {
            throw new BadRequestException("Uploaded file not found in storage");
        }

        String oldKey = hs.getPhotoUrl();
        hs.setPhotoUrl(objectKey);
        HomeService saved = repo.save(hs);

        if (oldKey != null && !oldKey.isBlank() && !oldKey.equals(objectKey) && isOwnedImageKey(hs, oldKey)) {
            presignStorageService.deleteObject(oldKey);
        }
        return toResponse(saved, null);
    }

    @Override
    @Transactional
    public HomeServiceResponse removeImage(UUID id) {
        HomeService hs = findOwnedMine(id);
        String oldKey = hs.getPhotoUrl();
        hs.setPhotoUrl(null);
        HomeService saved = repo.save(hs);

        if (oldKey != null && !oldKey.isBlank() && isOwnedImageKey(hs, oldKey)) {
            presignStorageService.deleteObject(oldKey);
        }
        return toResponse(saved, null);
    }

    private boolean isOwnedImageKey(HomeService hs, String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return false;
        }
        String expectedPrefix = storagePathBuilder.homeServiceImagePath(hs.getId()) + "/";
        return objectKey.startsWith(expectedPrefix);
    }

    private HomeService findOwnedMine(UUID id) {
        UUID userId = SecurityUtil.getCurrentUserId();
        HomeService hs = repo.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, ErrorCodes.RESOURCE_NOT_FOUND, "Home service not found"));
        if (hs.getOwner() == null || !userId.equals(hs.getOwner().getId())) {
            throw new AccessDeniedException("You can only manage your own home services");
        }
        return hs;
    }

    private Map<UUID, Double> loadDistances(List<HomeService> services, Double lat, Double lng) {
        if (lat == null || lng == null || services == null || services.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = services.stream().map(HomeService::getId).toList();
        Map<UUID, Double> distances = new HashMap<>();
        repo.findDistanceKmByIds(ids, lat, lng)
                .forEach(row -> distances.put(row.getId(), row.getDistanceKm()));
        return distances;
    }

    private void apply(HomeService hs, HomeServiceRequest r, ServiceCategory category) {
        hs.setCategory(category);
        hs.setName(r.name().trim());
        hs.setPhotoUrl(blankToNull(r.photoUrl()));
        hs.setDescription(blankToNull(r.description()));
        hs.setServicesOffered(blankToNull(r.servicesOffered()));
        hs.setServiceCharge(r.serviceCharge());
        hs.setPhoneNumber(r.phoneNumber().trim());
        hs.setWhatsappNumber(blankToNull(r.whatsappNumber()));
        hs.setAddress(blankToNull(r.address()));
        hs.setCity(blankToNull(r.city()));
        hs.setLatitude(r.latitude());
        hs.setLongitude(r.longitude());
        if (r.latitude() != null && r.longitude() != null) {
            hs.setLocation(spatialUtils.createPoint(r.latitude(), r.longitude()));
        } else {
            hs.setLocation(null);
        }
        if (r.active() != null) hs.setActive(r.active());
    }

    private HomeServiceResponse toResponse(HomeService hs, Double distanceKm) {
        ServiceCategory c = hs.getCategory();
        return new HomeServiceResponse(
                hs.getId(),
                c != null ? c.getId() : null,
                c != null ? c.getName() : null,
                c != null ? c.getIconKey() : null,
                hs.getName(),
                storageService.getFullUrl(hs.getPhotoUrl(), null),
                hs.getDescription(),
                hs.getServicesOffered(),
                hs.getServiceCharge(),
                hs.getPhoneNumber(),
                hs.getWhatsappNumber(),
                hs.getAddress(),
                hs.getCity(),
                hs.getLatitude(),
                hs.getLongitude(),
                distanceKm,
                hs.isActive(),
                hs.getApprovalStatus() != null ? hs.getApprovalStatus().name() : null,
                hs.getRejectionReason(),
                hs.getOwner() != null ? hs.getOwner().getId() : null);
    }

    private Pageable toPageable(PaginationRequest p) {
        int page = p == null || p.getPageNumber() == null || p.getPageNumber() < 0 ? 0 : p.getPageNumber();
        int size = p == null || p.getPageSize() == null || p.getPageSize() < 1 ? 10 : Math.min(p.getPageSize(), MAX_PAGE_SIZE);
        return PageRequest.of(page, size); // unsorted: HomeServiceSpecification applies a fixed DB ordering
    }

    private static String blankToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
