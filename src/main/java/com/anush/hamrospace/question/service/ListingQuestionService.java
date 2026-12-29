package com.anush.hamrospace.question.service;

import java.util.UUID;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.question.dto.request.QuestionAskRequest;
import com.anush.hamrospace.question.dto.request.QuestionReplyRequest;
import com.anush.hamrospace.question.dto.request.QuestionUpdateRequest;
import com.anush.hamrospace.question.dto.response.QuestionResponse;

public interface ListingQuestionService {

    /** Public: paginated, non-deleted questions with host replies for one listing. */
    PageResponse<QuestionResponse> getListingQuestions(UUID listingId, PaginationRequest page);

    /** Authenticated user asks a question on a listing they do not host. */
    QuestionResponse askQuestion(UUID listingId, QuestionAskRequest request);

    /** Author edits their own question (before the host has replied). */
    QuestionResponse updateQuestion(UUID questionId, QuestionUpdateRequest request);

    /** Author or admin soft-deletes a question. */
    QuestionResponse deleteQuestion(UUID questionId);

    /** Listing host answers a question, or edits the reply they already left. */
    QuestionResponse replyToQuestion(UUID questionId, QuestionReplyRequest request);
}
