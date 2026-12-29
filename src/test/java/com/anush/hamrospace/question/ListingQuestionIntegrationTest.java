package com.anush.hamrospace.question;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import com.anush.hamrospace.admin.dto.request.AdminQuestionFilterRequest;
import com.anush.hamrospace.admin.service.AdminQuestionService;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.enums.SubmissionSource;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.notification.entity.Notification;
import com.anush.hamrospace.notification.enums.NotificationCategory;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.repository.NotificationRepository;
import com.anush.hamrospace.question.dto.request.QuestionAskRequest;
import com.anush.hamrospace.question.dto.request.QuestionReplyRequest;
import com.anush.hamrospace.question.dto.request.QuestionUpdateRequest;
import com.anush.hamrospace.question.dto.response.QuestionResponse;
import com.anush.hamrospace.question.enums.QuestionStatus;
import com.anush.hamrospace.question.repository.ListingQuestionRepository;
import com.anush.hamrospace.question.service.ListingQuestionService;
import com.anush.hamrospace.support.IntegrationTestBeans;
import com.anush.hamrospace.user.entity.Profile;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

/**
 * End-to-end listing Q&A against a real PostgreSQL database: asking, replying,
 * moderation, soft deletion and the event-driven notifications.
 */
@SpringBootTest
@ActiveProfiles("it")
@Import(IntegrationTestBeans.class)
class ListingQuestionIntegrationTest {

    @Autowired
    private ListingQuestionService questionService;
    @Autowired
    private AdminQuestionService adminQuestionService;
    @Autowired
    private ListingQuestionRepository questionRepository;
    @Autowired
    private ListingRepository listingRepository;
    @Autowired
    private ListingTypeRepository listingTypeRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private NotificationRepository notificationRepository;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void askReplyPublicListAndEventDrivenNotifications() {
        User host = saveUser(UserRole.USER, "Host Person");
        User asker = saveUser(UserRole.USER, "Asker Person");
        Listing listing = saveListing(host);

        authenticate(asker);
        QuestionResponse asked = questionService.askQuestion(listing.getId(),
                new QuestionAskRequest("Is the room available from the first week of January?"));
        assertThat(asked.status()).isEqualTo(QuestionStatus.OPEN);
        assertThat(asked.authorName()).isEqualTo("Asker Person");

        // host was notified asynchronously after the question committed
        List<Notification> hostNotifications = notificationsFor(host);
        assertThat(hostNotifications).hasSize(1);
        assertThat(hostNotifications.get(0).getType()).isEqualTo(NotificationType.LISTING_QUESTION_ASKED);
        // reference points at the listing so a tap deep-links to its Q&A section
        assertThat(hostNotifications.get(0).getReferenceId()).isEqualTo(listing.getId());
        assertThat(hostNotifications.get(0).getReferenceType()).isEqualTo("LISTING");

        // anybody (even anonymous) can read the listing's questions
        SecurityContextHolder.clearContext();
        PageResponse<QuestionResponse> publicList =
                questionService.getListingQuestions(listing.getId(), new PaginationRequest());
        assertThat(publicList.getTotalElements()).isEqualTo(1);
        assertThat(publicList.getContent().get(0).questionText())
                .isEqualTo("Is the room available from the first week of January?");
        assertThat(publicList.getContent().get(0).answered()).isFalse();

        // host replies, asker is notified
        authenticate(host);
        QuestionResponse replied = questionService.replyToQuestion(asked.id(),
                new QuestionReplyRequest("Yes, it is free from January 3rd."));
        assertThat(replied.answered()).isTrue();
        assertThat(replied.repliedBy()).isEqualTo(host.getId());

        List<Notification> askerNotifications = notificationsFor(asker);
        assertThat(askerNotifications).hasSize(1);
        assertThat(askerNotifications.get(0).getType()).isEqualTo(NotificationType.LISTING_QUESTION_REPLIED);

        // public view now carries the reply
        PageResponse<QuestionResponse> answeredList =
                questionService.getListingQuestions(listing.getId(), new PaginationRequest());
        QuestionResponse item = answeredList.getContent().get(0);
        assertThat(item.answered()).isTrue();
        assertThat(item.replyText()).isEqualTo("Yes, it is free from January 3rd.");
        assertThat(item.status()).isEqualTo(QuestionStatus.ANSWERED);
    }

    @Test
    void permissionsAndSoftDeletionRules() {
        User host = saveUser(UserRole.USER, "Host Person");
        User asker = saveUser(UserRole.USER, "Asker Person");
        User stranger = saveUser(UserRole.USER, "Stranger Person");
        User admin = saveUser(UserRole.ADMIN, "Admin Person");
        Listing listing = saveListing(host);

        authenticate(host);
        assertThatThrownBy(() -> questionService.askQuestion(listing.getId(),
                new QuestionAskRequest("Asking on my own listing should fail.")))
                .isInstanceOf(BadRequestException.class);

        authenticate(asker);
        QuestionResponse asked = questionService.askQuestion(listing.getId(),
                new QuestionAskRequest("Is parking included with this room?"));

        // a stranger cannot reply, edit or delete it
        authenticate(stranger);
        assertThatThrownBy(() -> questionService.replyToQuestion(asked.id(),
                new QuestionReplyRequest("Stranger trying to answer this question.")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> questionService.updateQuestion(asked.id(),
                new QuestionUpdateRequest("Stranger trying to edit this question.")))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> questionService.deleteQuestion(asked.id()))
                .isInstanceOf(AccessDeniedException.class);

        // author can edit before the host answers
        authenticate(asker);
        QuestionResponse edited = questionService.updateQuestion(asked.id(),
                new QuestionUpdateRequest("Is one parking spot included with the room?"));
        assertThat(edited.questionText()).isEqualTo("Is one parking spot included with the room?");

        // once answered, the thread is locked for the author
        authenticate(host);
        questionService.replyToQuestion(asked.id(),
                new QuestionReplyRequest("Yes, one dedicated parking spot is included."));
        authenticate(asker);
        assertThatThrownBy(() -> questionService.updateQuestion(asked.id(),
                new QuestionUpdateRequest("Changing an answered question must fail.")))
                .isInstanceOf(ConflictException.class);

        // author soft-deletes: gone from public view, still visible to admins
        QuestionResponse deleted = questionService.deleteQuestion(asked.id());
        assertThat(deleted.deletedAt()).isNotNull();
        assertThat(deleted.deletedBy()).isEqualTo(asker.getId());

        PageResponse<QuestionResponse> publicList =
                questionService.getListingQuestions(listing.getId(), new PaginationRequest());
        assertThat(publicList.getTotalElements()).isZero();

        authenticate(admin);
        AdminQuestionFilterRequest filter = new AdminQuestionFilterRequest(
                listing.getId(), asker.getId(), true, null, null);
        PageResponse<QuestionResponse> adminDeleted =
                adminQuestionService.getQuestions(filter, new PaginationRequest());
        assertThat(adminDeleted.getTotalElements()).isEqualTo(1);
        assertThat(adminDeleted.getContent().get(0).status()).isEqualTo(QuestionStatus.DELETED);

        // soft-deleted questions are not reachable for public actions
        authenticate(host);
        assertThatThrownBy(() -> questionService.replyToQuestion(asked.id(),
                new QuestionReplyRequest("Replying to a deleted question must fail.")))
                .isInstanceOf(ResourceNotFoundException.class);

        // host got exactly one ask-notification and nothing for the deleted thread's reply
        assertThat(notificationsFor(host)).hasSize(1);
    }

    @Test
    void adminCanRemoveJustTheHostReply() {
        User host = saveUser(UserRole.USER, "Host Person");
        User asker = saveUser(UserRole.USER, "Asker Person");
        User admin = saveUser(UserRole.ADMIN, "Admin Person");
        Listing listing = saveListing(host);

        authenticate(asker);
        QuestionResponse asked = questionService.askQuestion(listing.getId(),
                new QuestionAskRequest("Does the room come with a water heater?"));

        authenticate(host);
        questionService.replyToQuestion(asked.id(),
                new QuestionReplyRequest("Yes, there is a heater in the bathroom."));

        authenticate(admin);
        QuestionResponse replyRemoved = adminQuestionService.deleteReply(asked.id());
        assertThat(replyRemoved.answered()).isFalse();
        assertThat(replyRemoved.replyText()).isNull();
        assertThat(replyRemoved.status()).isEqualTo(QuestionStatus.OPEN);

        // the question itself stays published
        PageResponse<QuestionResponse> publicList =
                questionService.getListingQuestions(listing.getId(), new PaginationRequest());
        assertThat(publicList.getTotalElements()).isEqualTo(1);
        assertThat(publicList.getContent().get(0).questionText())
                .isEqualTo("Does the room come with a water heater?");
        assertThat(publicList.getContent().get(0).replyText()).isNull();

        // the host can answer again after moderation
        authenticate(host);
        QuestionResponse reAnswered = questionService.replyToQuestion(asked.id(),
                new QuestionReplyRequest("Yes, the bathroom has a new water heater."));
        assertThat(reAnswered.answered()).isTrue();

        // admin listing without filters still returns the row, and deleted=false excludes nothing
        authenticate(admin);
        PageResponse<QuestionResponse> all = adminQuestionService.getQuestions(
                new AdminQuestionFilterRequest(listing.getId(), null, false, null, null),
                new PaginationRequest());
        assertThat(all.getTotalElements()).isEqualTo(1);
    }

    private List<Notification> notificationsFor(User user) {
        return notificationRepository
                .findInbox(user.getId(), NotificationCategory.IMPORTANT, PageRequest.of(0, 20))
                .getContent();
    }

    private void authenticate(User user) {
        UserPrincipal principal = new UserPrincipal(
                user.getId(), user.getEmail(), user.getRole(), user.getStatus());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private User saveUser(UserRole role, String fullName) {
        String suffix = UUID.randomUUID().toString();
        User user = new User();
        user.setEmail("qa-it-" + suffix + "@hamrospace.test");
        user.setPassword("not-a-real-hash");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);

        Profile profile = new Profile();
        profile.setFullName(fullName);
        user.setProfile(profile);
        return userRepository.save(user);
    }

    private Listing saveListing(User host) {
        String suffix = UUID.randomUUID().toString();
        ListingType type = new ListingType();
        type.setCode("QA_" + suffix.substring(0, 8).toUpperCase());
        type.setName("Q&A Integration Type");
        type.setAllowedPurposes(new LinkedHashSet<>(List.of(ListingPurpose.FOR_RENT)));
        type = listingTypeRepository.save(type);

        Listing listing = new Listing();
        listing.setHost(host);
        listing.setTitle("Q&A integration listing");
        listing.setSlug("qa-it-listing-" + suffix);
        listing.setDescription("Listing used by the Q&A integration test");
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
