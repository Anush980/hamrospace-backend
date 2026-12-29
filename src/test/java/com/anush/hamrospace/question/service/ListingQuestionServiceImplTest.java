package com.anush.hamrospace.question.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.question.dto.request.QuestionAskRequest;
import com.anush.hamrospace.question.dto.request.QuestionReplyRequest;
import com.anush.hamrospace.question.dto.request.QuestionUpdateRequest;
import com.anush.hamrospace.question.entity.ListingQuestion;
import com.anush.hamrospace.question.event.QuestionAskedEvent;
import com.anush.hamrospace.question.event.QuestionRepliedEvent;
import com.anush.hamrospace.question.mapper.QuestionMapper;
import com.anush.hamrospace.question.repository.ListingQuestionRepository;
import com.anush.hamrospace.question.service.impl.ListingQuestionServiceImpl;
import com.anush.hamrospace.user.entity.Profile;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

/** Permission, validation and event-publication rules for listing Q&A. */
class ListingQuestionServiceImplTest {

    private ListingQuestionRepository questionRepository;
    private ListingRepository listingRepository;
    private UserRepository userRepository;
    private ApplicationEventPublisher eventPublisher;
    private ListingQuestionServiceImpl service;

    private User host;
    private User asker;
    private User admin;
    private Listing listing;

    @BeforeEach
    void setUp() {
        questionRepository = mock(ListingQuestionRepository.class);
        listingRepository = mock(ListingRepository.class);
        userRepository = mock(UserRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);

        service = new ListingQuestionServiceImpl(
                questionRepository, listingRepository, userRepository,
                new QuestionMapper(), eventPublisher);

        host = user(UserRole.USER, "Host Person");
        asker = user(UserRole.USER, "Asker Person");
        admin = user(UserRole.ADMIN, "Admin Person");

        listing = new Listing();
        listing.setHost(host);
        listing.setTitle("Sunny room in Patan");

        when(userRepository.findByIdAndDeletedAtIsNull(host.getId())).thenReturn(Optional.of(host));
        when(userRepository.findByIdAndDeletedAtIsNull(asker.getId())).thenReturn(Optional.of(asker));
        when(userRepository.findByIdAndDeletedAtIsNull(admin.getId())).thenReturn(Optional.of(admin));
        when(listingRepository.findByIdAndDeletedAtIsNull(any())).thenReturn(Optional.of(listing));
        when(questionRepository.save(any(ListingQuestion.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void askQuestionStoresQuestionAndNotifiesHost() {
        authenticate(asker);

        var response = service.askQuestion(listing.getId(),
                new QuestionAskRequest("  Is the room still available?  "));

        assertThat(response.questionText()).isEqualTo("Is the room still available?");
        assertThat(response.status().name()).isEqualTo("OPEN");
        assertThat(response.authorName()).isEqualTo("Asker Person");

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertThat(captor.getValue()).isInstanceOf(QuestionAskedEvent.class);
        QuestionAskedEvent event = (QuestionAskedEvent) captor.getValue();
        assertThat(event.recipientId()).isEqualTo(host.getId());
        assertThat(event.listingTitle()).isEqualTo("Sunny room in Patan");
        assertThat(event.askerName()).isEqualTo("Asker Person");
    }

    @Test
    void hostCannotAskQuestionOnOwnListing() {
        authenticate(host);

        assertThatThrownBy(() -> service.askQuestion(listing.getId(),
                new QuestionAskRequest("Can I ask myself about my own place?")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("own listing");

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void askingOnMissingListingIsNotFound() {
        authenticate(asker);
        when(listingRepository.findByIdAndDeletedAtIsNull(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.askQuestion(UUID.randomUUID(),
                new QuestionAskRequest("Is this listing still around?")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void onlyListingHostCanReplyAndAuthorIsNotified() {
        ListingQuestion question = savedQuestion(questionRepository, listing, asker);
        authenticate(asker);

        assertThatThrownBy(() -> service.replyToQuestion(question.getId(),
                new QuestionReplyRequest("I am not the host but trying to answer")))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("listing host");

        authenticate(host);
        var response = service.replyToQuestion(question.getId(),
                new QuestionReplyRequest("  Yes, it is available from next week.  "));

        assertThat(response.answered()).isTrue();
        assertThat(response.replyText()).isEqualTo("Yes, it is available from next week.");
        assertThat(response.repliedBy()).isEqualTo(host.getId());
        assertThat(response.status().name()).isEqualTo("ANSWERED");

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        QuestionRepliedEvent event = (QuestionRepliedEvent) captor.getValue();
        assertThat(event.recipientId()).isEqualTo(asker.getId());
    }

    @Test
    void hostCanUpdateExistingReplyWithoutDuplicatingIt() {
        ListingQuestion question = savedQuestion(questionRepository, listing, asker);
        authenticate(host);

        service.replyToQuestion(question.getId(), new QuestionReplyRequest("First version of the reply."));
        var updated = service.replyToQuestion(question.getId(), new QuestionReplyRequest("Second version of the reply."));

        assertThat(updated.replyText()).isEqualTo("Second version of the reply.");
        assertThat(question.getReplyText()).isEqualTo("Second version of the reply.");
        assertThat(updated.repliedAt()).isNotNull();
    }

    @Test
    void onlyAuthorCanEditAQuestionAndOnlyBeforeItIsAnswered() {
        ListingQuestion question = savedQuestion(questionRepository, listing, asker);

        authenticate(host);
        assertThatThrownBy(() -> service.updateQuestion(question.getId(),
                new QuestionUpdateRequest("Editing someone else's question text")))
                .isInstanceOf(AccessDeniedException.class);

        authenticate(asker);
        question.applyReply(host, "Yes, still available.");
        when(questionRepository.findByIdAndDeletedAtIsNull(question.getId())).thenReturn(Optional.of(question));

        assertThatThrownBy(() -> service.updateQuestion(question.getId(),
                new QuestionUpdateRequest("Trying to change an answered question")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("host has replied");
    }

    @Test
    void authorCanEditOwnUnansweredQuestion() {
        ListingQuestion question = savedQuestion(questionRepository, listing, asker);
        authenticate(asker);

        var updated = service.updateQuestion(question.getId(),
                new QuestionUpdateRequest("Rephrased: is parking included with the room?"));

        assertThat(updated.questionText()).isEqualTo("Rephrased: is parking included with the room?");
    }

    @Test
    void deleteIsLimitedToAuthorOrAdmin() {
        ListingQuestion question = savedQuestion(questionRepository, listing, asker);

        authenticate(host);
        assertThatThrownBy(() -> service.deleteQuestion(question.getId()))
                .isInstanceOf(AccessDeniedException.class);

        authenticate(admin);
        var deletedByAdmin = service.deleteQuestion(question.getId());
        assertThat(deletedByAdmin.deletedAt()).isNotNull();
        assertThat(deletedByAdmin.deletedBy()).isEqualTo(admin.getId());
        assertThat(deletedByAdmin.status().name()).isEqualTo("DELETED");
    }

    @Test
    void softDeletedQuestionIsGoneForPublicActions() {
        ListingQuestion question = savedQuestion(questionRepository, listing, asker);
        question.setDeletedAt(java.time.Instant.now());
        when(questionRepository.findByIdAndDeletedAtIsNull(question.getId())).thenReturn(Optional.empty());

        authenticate(asker);
        assertThatThrownBy(() -> service.updateQuestion(question.getId(),
                new QuestionUpdateRequest("Editing a deleted question should not work")))
                .isInstanceOf(ResourceNotFoundException.class);

        authenticate(host);
        assertThatThrownBy(() -> service.replyToQuestion(question.getId(),
                new QuestionReplyRequest("Replying to a deleted question should not work")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void publicListOfMissingListingIsNotFound() {
        when(listingRepository.findByIdAndDeletedAtIsNull(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getListingQuestions(UUID.randomUUID(),
                new com.anush.hamrospace.common.pagination.PaginationRequest()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // helpers

    private void authenticate(User user) {
        UserPrincipal principal = new UserPrincipal(
                user.getId(), user.getEmail(), user.getRole(), user.getStatus());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private User user(UserRole role, String fullName) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("qa-" + UUID.randomUUID() + "@hamrospace.test");
        user.setPassword("not-a-real-hash");
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);

        Profile profile = new Profile();
        profile.setFullName(fullName);
        user.setProfile(profile);
        return user;
    }

    private ListingQuestion savedQuestion(ListingQuestionRepository repo, Listing listing, User author) {
        ListingQuestion question = new ListingQuestion();
        question.setId(UUID.randomUUID());
        question.setListing(listing);
        question.setAuthor(author);
        question.setQuestionText("Is the room still available?");
        when(repo.findByIdAndDeletedAtIsNull(question.getId())).thenReturn(Optional.of(question));
        return question;
    }
}
