package com.anush.hamrospace.question.service.impl;

import java.time.Instant;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.pagination.PaginationUtil;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.question.dto.request.QuestionAskRequest;
import com.anush.hamrospace.question.dto.request.QuestionReplyRequest;
import com.anush.hamrospace.question.dto.request.QuestionUpdateRequest;
import com.anush.hamrospace.question.dto.response.QuestionResponse;
import com.anush.hamrospace.question.entity.ListingQuestion;
import com.anush.hamrospace.question.enums.QuestionStatus;
import com.anush.hamrospace.question.event.QuestionAskedEvent;
import com.anush.hamrospace.question.event.QuestionRepliedEvent;
import com.anush.hamrospace.question.mapper.QuestionMapper;
import com.anush.hamrospace.question.repository.ListingQuestionRepository;
import com.anush.hamrospace.question.service.ListingQuestionService;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class ListingQuestionServiceImpl implements ListingQuestionService {

    private final ListingQuestionRepository questionRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;
    private final QuestionMapper questionMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<QuestionResponse> getListingQuestions(UUID listingId, PaginationRequest page) {
        // A missing or soft-deleted listing is a 404, not an empty page.
        listingRepository.findByIdAndDeletedAtIsNull(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        Pageable pageable = PaginationUtil.of(page);
        Page<ListingQuestion> questions =
                questionRepository.findByListingIdAndDeletedAtIsNull(listingId, pageable);

        return PageResponse.from(questions, questionMapper::toResponse);
    }

    @Override
    public QuestionResponse askQuestion(UUID listingId, QuestionAskRequest request) {
        UUID authorId = SecurityUtil.getCurrentUserId();
        User author = userRepository.findByIdAndDeletedAtIsNull(authorId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Listing listing = listingRepository.findByIdAndDeletedAtIsNull(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        User host = listing.getHost();
        if (host != null && authorId.equals(host.getId())) {
            throw new BadRequestException("You cannot ask a question on your own listing");
        }

        ListingQuestion question = new ListingQuestion();
        question.setListing(listing);
        question.setAuthor(author);
        question.setQuestionText(normalise(request.questionText()));

        ListingQuestion saved = questionRepository.save(question);

        if (host != null) {
            eventPublisher.publishEvent(new QuestionAskedEvent(
                    saved.getId(),
                    listing.getId(),
                    listing.getTitle(),
                    host.getId(),
                    questionMapper.authorName(author),
                    saved.getQuestionText()));
        }

        return questionMapper.toResponse(saved);
    }

    @Override
    public QuestionResponse updateQuestion(UUID questionId, QuestionUpdateRequest request) {
        UUID userId = SecurityUtil.getCurrentUserId();
        ListingQuestion question = findActiveQuestion(questionId);

        if (!question.getAuthor().getId().equals(userId)) {
            throw new AccessDeniedException("Only the author can edit this question");
        }
        if (question.isAnswered()) {
            throw new ConflictException("A question cannot be edited once the host has replied");
        }

        question.setQuestionText(normalise(request.questionText()));
        return questionMapper.toResponse(questionRepository.save(question));
    }

    @Override
    public QuestionResponse deleteQuestion(UUID questionId) {
        UUID userId = SecurityUtil.getCurrentUserId();
        ListingQuestion question = findActiveQuestion(questionId);

        boolean isAuthor = question.getAuthor().getId().equals(userId);
        if (!isAuthor && !isAdmin()) {
            throw new AccessDeniedException("Only the author or an admin can delete this question");
        }

        question.setDeletedAt(Instant.now());
        question.setDeletedBy(userId);
        return questionMapper.toResponse(questionRepository.save(question));
    }

    @Override
    public QuestionResponse replyToQuestion(UUID questionId, QuestionReplyRequest request) {
        UUID userId = SecurityUtil.getCurrentUserId();
        User replier = userRepository.findByIdAndDeletedAtIsNull(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ListingQuestion question = findActiveQuestion(questionId);

        User host = question.getListing().getHost();
        if (host == null || !host.getId().equals(userId)) {
            throw new AccessDeniedException("Only the listing host can reply to this question");
        }

        question.applyReply(replier, normalise(request.replyText()));
        ListingQuestion saved = questionRepository.save(question);

        // The question author is told about the answer. Replying to your own question
        // cannot happen (hosts cannot ask on their own listing), but guard anyway.
        User questionAuthor = question.getAuthor();
        if (questionAuthor != null && !questionAuthor.getId().equals(userId)) {
            eventPublisher.publishEvent(new QuestionRepliedEvent(
                    saved.getId(),
                    question.getListing().getId(),
                    question.getListing().getTitle(),
                    questionAuthor.getId(),
                    saved.getReplyText()));
        }

        return questionMapper.toResponse(saved);
    }

    // helpers

    private ListingQuestion findActiveQuestion(UUID questionId) {
        return questionRepository.findByIdAndDeletedAtIsNull(questionId)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found"));
    }

    private boolean isAdmin() {
        return SecurityUtil.getCurrentUser().getRole() == UserRole.ADMIN;
    }

    private String normalise(String text) {
        return text == null ? null : text.trim();
    }

}
