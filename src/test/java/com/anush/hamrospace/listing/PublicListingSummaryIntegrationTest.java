package com.anush.hamrospace.listing;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.admin.dto.request.AdminListingFilterRequest;
import com.anush.hamrospace.admin.service.AdminListingService;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.enums.SubmissionSource;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.listing.dto.response.ListingDetailedResponse;
import com.anush.hamrospace.listing.dto.response.PublicListingSummaryResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingImage;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.entity.ListingTypeSpecification;
import com.anush.hamrospace.listing.entity.SpecDefinition;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.enums.SpecInputType;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.listing.repository.ListingTypeSpecificationRepository;
import com.anush.hamrospace.listing.repository.SpecDefinitionRepository;
import com.anush.hamrospace.listing.service.ListingService;
import com.anush.hamrospace.recommendation.dto.RecommendedListingResponse;
import com.anush.hamrospace.recommendation.service.RecommendationService;
import com.anush.hamrospace.support.IntegrationTestBeans;
import com.anush.hamrospace.user.entity.Profile;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("it")
@Import(IntegrationTestBeans.class)
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class PublicListingSummaryIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    @Autowired private ListingService listingService;
    @Autowired private RecommendationService recommendationService;
    @Autowired private AdminListingService adminListingService;
    @Autowired private ListingRepository listingRepository;
    @Autowired private ListingTypeRepository listingTypeRepository;
    @Autowired private SpecDefinitionRepository specDefinitionRepository;
    @Autowired private ListingTypeSpecificationRepository linkRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SessionFactory sessionFactory;

    @BeforeEach
    void seed() {
        listingRepository.deleteAll();
        linkRepository.deleteAll();
        specDefinitionRepository.deleteAll();
        listingTypeRepository.deleteAll();
        userRepository.deleteAll();

        User host = new User();
        host.setEmail("summary-" + UUID.randomUUID() + "@hamrospace.test");
        host.setPassword("not-a-real-hash");
        host.setRole(UserRole.USER);
        host.setStatus(UserStatus.ACTIVE);
        host.setEmailVerified(true);
        Profile profile = new Profile();
        profile.setFullName("Summary Host");
        profile.setPhoneNumber("+977-9800000000");
        host.setProfile(profile);
        host = userRepository.save(host);

        ListingType type = new ListingType();
        type.setCode("HOUSE_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        type.setName("House");
        type.setIcon("home");
        type.setAllowedPurposes(new java.util.LinkedHashSet<>(List.of(ListingPurpose.FOR_RENT)));
        type.setActive(true);
        type = listingTypeRepository.save(type);

        SpecDefinition room = new SpecDefinition();
        room.setCode("room_type");
        room.setName("Room type");
        room.setIcon("bed");
        room.setInputType(SpecInputType.SELECT);
        room.setOptions(new ArrayList<>(List.of("PRIVATE_ROOM", "ENTIRE_PLACE")));
        room.setActive(true);
        room = specDefinitionRepository.save(room);

        ListingTypeSpecification link = new ListingTypeSpecification();
        link.setListingType(type);
        link.setSpecification(room);
        link.setDisplayOrder(1);
        linkRepository.save(link);

        GeometryFactory geometry = new GeometryFactory(new PrecisionModel(), 4326);
        List<Listing> listings = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Listing l = new Listing();
            l.setHost(host);
            l.setTitle("Listing " + i);
            l.setSlug("listing-" + i + "-" + UUID.randomUUID());
            l.setDescription("A nice place number " + i);
            l.setSubmissionSource(SubmissionSource.HOST_DIRECT);
            l.setName("Host");
            l.setPhoneNumber("+977-9800000000");
            l.setRent(new BigDecimal("15000"));
            l.setAddress("Street " + i + ", Baneshwor, Kathmandu");
            if (i == 0) l.setArea(null);
            else l.setArea("Baneshwor, Kathmandu");
            l.setCoordinates(geometry.createPoint(new Coordinate(85.324 + i * 0.001, 27.717 + i * 0.001)));
            l.setStatus(ListingStatus.ACTIVE);
            l.setPricingType(PricingType.PER_MONTH);
            l.setBookingMode(BookingMode.DIRECT);
            l.setListingType(type);
            l.setPurpose(ListingPurpose.FOR_RENT);
            l.setSpecifications(new java.util.HashMap<>(Map.of("room_type", "PRIVATE_ROOM", "bedrooms", 2)));
            l.setVerified(true);
            l.setAvailable(true);
            l.setActive(true);
            l.setAverageRating(new BigDecimal("4.50"));
            l.setReviewCount(2);
            l.setNegotiable(true);
            l.setRejectionReason("internal rejection reason");
            l.setIdempotencyKey("idem-key-" + i);
            ListingImage img = new ListingImage();
            img.setObjectKey("listings/cover-" + i + ".jpg");
            img.setDisplayOrder(0);
            l.addImage(img);
            listings.add(l);
        }
        listingRepository.saveAll(listings);
    }

    private Statistics stats() {
        Statistics s = sessionFactory.getStatistics();
        s.clear();
        return s;
    }

    private long callPublicList() throws Exception {
        Statistics s = stats();
        PageResponse<PublicListingSummaryResponse> page = listingService.searchListingsPublic(
                emptyFilter(), pageRequest());
        long queries = s.getPrepareStatementCount();
        byte[] bytes = JSON.writeValueAsBytes(page);
        System.out.println("AFTER public-list queries=" + queries + " bytes=" + bytes.length);
        String json = new String(bytes, StandardCharsets.UTF_8);
        org.assertj.core.api.Assertions.assertThat(json)
                .doesNotContain("idempotencyKey")
                .doesNotContain("rejectionReason")
                .doesNotContain("address");
        org.assertj.core.api.Assertions.assertThat(page.getContent()).hasSize(10);
        PageResponse<PublicListingSummaryResponse> all = listingService.searchListingsPublic(
                emptyFilter(), pageRequest(0, 12));
        PublicListingSummaryResponse fallbackArea = all.getContent().stream()
                .filter(item -> item.title().equals("Listing 0"))
                .findFirst().orElseThrow();
        org.assertj.core.api.Assertions.assertThat(fallbackArea.area()).isEqualTo("Baneshwor, Kathmandu");
        org.assertj.core.api.Assertions.assertThat(fallbackArea.listingType().code()).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(fallbackArea.listingType().icon()).isEqualTo("home");
        org.assertj.core.api.Assertions.assertThat(fallbackArea.specifications()).extracting("code").containsOnly("room_type");
        org.assertj.core.api.Assertions.assertThat(queries).isLessThanOrEqualTo(5);
        return queries;
    }

    private void callRecommendations() throws Exception {
        Statistics s = stats();
        PageResponse<RecommendedListingResponse> page = recommendationService.getHomeRecommendations(
                "best_match", emptyFilter(), pageRequest());
        long queries = s.getPrepareStatementCount();
        byte[] bytes = JSON.writeValueAsBytes(page);
        System.out.println("AFTER recommendations queries=" + queries + " bytes=" + bytes.length);
        String json = new String(bytes, StandardCharsets.UTF_8);
        org.assertj.core.api.Assertions.assertThat(json).doesNotContain("idempotencyKey").doesNotContain("rejectionReason").doesNotContain("address");
        org.assertj.core.api.Assertions.assertThat(queries).isLessThanOrEqualTo(4);
    }

    private ListingFilterRequest emptyFilter() {
        return new ListingFilterRequest(null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private PaginationRequest pageRequest() {
        return pageRequest(0, 10);
    }

    private PaginationRequest pageRequest(int page, int size) {
        PaginationRequest p = new PaginationRequest();
        p.setPageNumber(page);
        p.setPageSize(size);
        return p;
    }

    @Test
    void measure() throws Exception {
        callPublicList();
        callRecommendations();
    }

    @Test
    void publicDetailHidesOwnerFieldsAndOwnerAdminKeepThem() throws Exception {
        Listing listing = listingRepository.findAll().get(0);
        ListingDetailedResponse publicDetail = listingService.getListingById(listing.getId());
        org.assertj.core.api.Assertions.assertThat(publicDetail.idempotencyKey()).isNull();
        org.assertj.core.api.Assertions.assertThat(publicDetail.rejectionReason()).isNull();
        String publicJson = JSON.writeValueAsString(publicDetail);
        org.assertj.core.api.Assertions.assertThat(publicJson)
                .doesNotContain("idempotencyKey")
                .doesNotContain("rejectionReason");

        User host = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.USER).findFirst().orElseThrow();
        authenticate(host);
        ListingDetailedResponse ownerDetail = listingService.getListingById(listing.getId());
        org.assertj.core.api.Assertions.assertThat(ownerDetail.idempotencyKey()).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(ownerDetail.rejectionReason()).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(JSON.writeValueAsString(ownerDetail))
                .contains("idempotencyKey").contains("rejectionReason");
        SecurityContextHolder.clearContext();

        User admin = new User();
        admin.setEmail("admin-" + UUID.randomUUID() + "@hamrospace.test");
        admin.setPassword("x");
        admin.setRole(UserRole.ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        admin.setEmailVerified(true);
        Profile profile = new Profile();
        profile.setFullName("Admin");
        profile.setPhoneNumber("+977-9800000001");
        admin.setProfile(profile);
        admin = userRepository.save(admin);
        authenticate(admin);
        ListingDetailedResponse adminDetail = listingService.getListingById(listing.getId());
        org.assertj.core.api.Assertions.assertThat(adminDetail.idempotencyKey()).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(adminDetail.rejectionReason()).isNotBlank();
        var adminPage = adminListingService.getListings(
                new AdminListingFilterRequest(null, null), pageRequest());
        org.assertj.core.api.Assertions.assertThat(adminPage.getContent().get(0).idempotencyKey()).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(adminPage.getContent().get(0).rejectionReason()).isNotBlank();
        SecurityContextHolder.clearContext();
    }

    private void authenticate(User user) {
        var principal = new com.anush.hamrospace.core.security.user.UserPrincipal(
                user.getId(), user.getEmail(), user.getRole(), user.getStatus());
        SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
    }
}
