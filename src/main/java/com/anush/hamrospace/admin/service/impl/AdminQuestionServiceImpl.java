package com.anush.hamrospace.admin.service.impl;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.admin.dto.request.AdminQuestionFilterRequest;
import com.anush.hamrospace.admin.service.AdminQuestionService;
import com.anush.hamrospace.admin.specification.AdminQuestionSpecification;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.pagination.PaginationUtil;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.question.dto.response.QuestionResponse;
import com.anush.hamrospace.question.entity.ListingQuestion;
import com.anush.hamrospace.question.mapper.QuestionMapper;
import com.anush.hamrospace.question.repository.ListingQuestionRepository;
import com.anush.hamrospace.user.enums.UserRole;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class AdminQuestionServiceImpl implements AdminQuestionService {

    private final ListingQuestionRepository questionRepository;
    private final QuestionMapper questionMapper;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<QuestionResponse> getQuestions(AdminQuestionFilterRequest filter, PaginationRequest page) {
        requireAdmin();

        Pageable pageable = PaginationUtil.of(page);
        Specification<ListingQuestion> spec = AdminQuestionSpecification.buildSpecification(filter);
        Page<ListingQuestion> questions = questionRepository.findAll(spec, pageable);

        return PageResponse.from(questions, questionMapper::toResponse);
    }

    @Override
    public QuestionResponse deleteQuestion(UUID questionId) {
        UUID adminId = requireAdmin();

        ListingQuestion question = findQuestion(questionId);
        question.setDeletedAt(Instant.now());
        question.setDeletedBy(adminId);

        return questionMapper.toResponse(questionRepository.save(question));
    }

    @Override
    public QuestionResponse deleteReply(UUID questionId) {
        UUID adminId = requireAdmin();

        ListingQuestion question = findQuestion(questionId);
        question.removeReply(adminId);

        return questionMapper.toResponse(questionRepository.save(question));
    }

    private ListingQuestion findQuestion(UUID id) {
        return questionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Question not found"));
    }

    private UUID requireAdmin() {
        if (SecurityUtil.getCurrentUser().getRole() != UserRole.ADMIN) {
            throw new AccessDeniedException("Admin access required");
        }
        return SecurityUtil.getCurrentUserId();
    }
}
