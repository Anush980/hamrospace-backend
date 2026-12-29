package com.anush.hamrospace.question;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.anush.hamrospace.common.enums.SubmissionSource;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.support.IntegrationTestBeans;
import com.anush.hamrospace.user.entity.Profile;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

/**
 * Q&A endpoints through the real security filter chain: public reading, authenticated
 * asking, host-only replying and admin-only moderation.
 */
@SpringBootTest
@ActiveProfiles("it")
@Import(IntegrationTestBeans.class)
class QuestionSecurityIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ListingRepository listingRepository;
    @Autowired
    private ListingTypeRepository listingTypeRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void guestsCanReadListingQuestions() throws Exception {
        Listing listing = saveListing(saveUser(UserRole.USER));

        mockMvc.perform(get("/v1/listings/{listingId}/questions", listing.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void askingRequiresAuthentication() throws Exception {
        Listing listing = saveListing(saveUser(UserRole.USER));

        mockMvc.perform(post("/v1/listings/{listingId}/questions", listing.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionText\":\"Can a guest post this question?\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tooShortQuestionIsRejected() throws Exception {
        User host = saveUser(UserRole.USER);
        User asker = saveUser(UserRole.USER);
        Listing listing = saveListing(host);

        mockMvc.perform(post("/v1/listings/{listingId}/questions", listing.getId())
                        .with(authentication(authFor(asker)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionText\":\"hi\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void askingReplyingEditingAndDeletingThroughHttp() throws Exception {
        User host = saveUser(UserRole.USER);
        User asker = saveUser(UserRole.USER);
        User stranger = saveUser(UserRole.USER);
        Listing listing = saveListing(host);

        String created = mockMvc.perform(post("/v1/listings/{listingId}/questions", listing.getId())
                        .with(authentication(authFor(asker)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionText\":\"Is the flat available from next month?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answered").value(false))
                .andReturn().getResponse().getContentAsString();

        String questionId = com.jayway.jsonpath.JsonPath.read(created, "$.data.id");

        // a random user cannot reply to the question
        mockMvc.perform(post("/v1/questions/{id}/reply", questionId)
                        .with(authentication(authFor(stranger)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replyText\":\"I am not the host but trying to answer this.\"}"))
                .andExpect(status().isForbidden());

        // the listing host can
        mockMvc.perform(post("/v1/questions/{id}/reply", questionId)
                        .with(authentication(authFor(host)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replyText\":\"Yes, the flat is available from the 1st.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answered").value(true));

        // a stranger cannot edit or delete the asker's question
        mockMvc.perform(put("/v1/questions/{id}", questionId)
                        .with(authentication(authFor(stranger)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionText\":\"Stranger editing this question should fail.\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/v1/questions/{id}", questionId)
                        .with(authentication(authFor(stranger))))
                .andExpect(status().isForbidden());

        // the author cannot edit it any more once the host answered
        mockMvc.perform(put("/v1/questions/{id}", questionId)
                        .with(authentication(authFor(asker)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionText\":\"Changing the question after the reply.\"}"))
                .andExpect(status().isConflict());

        // the author can soft-delete it, and it disappears from the public list
        mockMvc.perform(delete("/v1/questions/{id}", questionId)
                        .with(authentication(authFor(asker))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/v1/listings/{listingId}/questions", listing.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void adminModerationEndpointsAreAdminOnly() throws Exception {
        User host = saveUser(UserRole.USER);
        User asker = saveUser(UserRole.USER);
        User admin = saveUser(UserRole.ADMIN);
        Listing listing = saveListing(host);

        String created = mockMvc.perform(post("/v1/listings/{listingId}/questions", listing.getId())
                        .with(authentication(authFor(asker)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionText\":\"Is there a security deposit for this place?\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String questionId = com.jayway.jsonpath.JsonPath.read(created, "$.data.id");

        mockMvc.perform(post("/v1/questions/{id}/reply", questionId)
                        .with(authentication(authFor(host)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replyText\":\"Yes, one month rent as a refundable deposit.\"}"))
                .andExpect(status().isOk());

        // a normal user is refused admin moderation
        mockMvc.perform(get("/v1/admin/questions").with(authentication(authFor(asker))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/v1/admin/questions").with(authentication(authFor(admin))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").isNumber());

        mockMvc.perform(delete("/v1/admin/questions/{id}/reply", questionId)
                        .with(authentication(authFor(admin))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.answered").value(false));

        mockMvc.perform(delete("/v1/questions/{id}", questionId)
                        .with(authentication(authFor(admin))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELETED"));
    }

    private UsernamePasswordAuthenticationToken authFor(User user) {
        UserPrincipal principal = new UserPrincipal(
                user.getId(), user.getEmail(), user.getRole(), user.getStatus());
        return new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
    }

    private User saveUser(UserRole role) {
        String suffix = UUID.randomUUID().toString();
        User user = new User();
        user.setEmail("qa-sec-" + suffix + "@hamrospace.test");
        user.setPassword("not-a-real-hash");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);

        Profile profile = new Profile();
        profile.setFullName("Q&A Tester");
        user.setProfile(profile);
        return userRepository.save(user);
    }

    private Listing saveListing(User host) {
        String suffix = UUID.randomUUID().toString();
        ListingType type = new ListingType();
        type.setCode("QAS_" + suffix.substring(0, 8).toUpperCase());
        type.setName("Q&A Security Type");
        type.setAllowedPurposes(new LinkedHashSet<>(List.of(ListingPurpose.FOR_RENT)));
        type = listingTypeRepository.save(type);

        Listing listing = new Listing();
        listing.setHost(host);
        listing.setTitle("Q&A security listing");
        listing.setSlug("qa-sec-listing-" + suffix);
        listing.setDescription("Listing used by the Q&A security test");
        listing.setSubmissionSource(SubmissionSource.HOST_DIRECT);
        listing.setName("Q&A Host");
        listing.setPhoneNumber("+977-9800000000");
        listing.setRent(new BigDecimal("15000"));
        listing.setAddress("Kathmandu");
        listing.setCoordinates(new GeometryFactory(new PrecisionModel(), 4326)
                .createPoint(new Coordinate(85.3240, 27.7172)));
        listing.setStatus(ListingStatus.ACTIVE);
        listing.setPricingType(PricingType.PER_MONTH);
        listing.setBookingMode(BookingMode.DIRECT);
        listing.setNegotiable(false);
        listing.setVerified(true);
        listing.setListingType(type);
        listing.setPurpose(ListingPurpose.FOR_RENT);
        listing.setAvailable(true);
        listing.setActive(true);
        return listingRepository.save(listing);
    }
}
