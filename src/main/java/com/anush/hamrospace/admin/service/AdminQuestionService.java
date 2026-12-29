package com.anush.hamrospace.admin.service;

import java.util.UUID;

import com.anush.hamrospace.admin.dto.request.AdminQuestionFilterRequest;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.question.dto.response.QuestionResponse;

public interface AdminQuestionService {

    /** Admin view of all Q&A records, soft-deleted included unless filtered out. */
    PageResponse<QuestionResponse> getQuestions(AdminQuestionFilterRequest filter, PaginationRequest page);

    /** Admin soft-deletes a question (audit trail keeps who did it). */
    QuestionResponse deleteQuestion(UUID questionId);

    /** Admin removes only the host reply; the question stays published. */
    QuestionResponse deleteReply(UUID questionId);
}
