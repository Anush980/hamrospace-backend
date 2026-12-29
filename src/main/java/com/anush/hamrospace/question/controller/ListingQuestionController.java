package com.anush.hamrospace.question.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.question.dto.request.QuestionAskRequest;
import com.anush.hamrospace.question.dto.request.QuestionReplyRequest;
import com.anush.hamrospace.question.dto.request.QuestionUpdateRequest;
import com.anush.hamrospace.question.dto.response.QuestionResponse;
import com.anush.hamrospace.question.service.ListingQuestionService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION)
public class ListingQuestionController {

    private final ListingQuestionService questionService;

    @GetMapping(ApiPath.LISTING + ApiPath.ID + ApiPath.QUESTION)
    @Operation(summary = "Public listing questions and host replies")
    public ApiResponse<PageResponse<QuestionResponse>> getListingQuestions(
            @PathVariable("id") UUID listingId,
            @Valid PaginationRequest page) {
        return ApiResponse.ok("Questions fetched successfully",
                questionService.getListingQuestions(listingId, page));
    }

    @PostMapping(ApiPath.LISTING + ApiPath.ID + ApiPath.QUESTION)
    @Operation(summary = "Ask a question about a listing")
    public ApiResponse<QuestionResponse> askQuestion(
            @PathVariable("id") UUID listingId,
            @Valid @RequestBody QuestionAskRequest request) {
        return ApiResponse.ok("Question posted successfully",
                questionService.askQuestion(listingId, request));
    }

    @PutMapping(ApiPath.QUESTION + ApiPath.ID)
    @Operation(summary = "Edit your own question (before the host replies)")
    public ApiResponse<QuestionResponse> updateQuestion(
            @PathVariable("id") UUID questionId,
            @Valid @RequestBody QuestionUpdateRequest request) {
        return ApiResponse.ok("Question updated successfully",
                questionService.updateQuestion(questionId, request));
    }

    @DeleteMapping(ApiPath.QUESTION + ApiPath.ID)
    @Operation(summary = "Soft-delete a question (author or admin)")
    public ApiResponse<QuestionResponse> deleteQuestion(@PathVariable("id") UUID questionId) {
        return ApiResponse.ok("Question deleted successfully",
                questionService.deleteQuestion(questionId));
    }

    @PostMapping(ApiPath.QUESTION + ApiPath.ID + "/reply")
    @Operation(summary = "Listing host replies to a question, or updates the existing reply")
    public ApiResponse<QuestionResponse> replyToQuestion(
            @PathVariable("id") UUID questionId,
            @Valid @RequestBody QuestionReplyRequest request) {
        return ApiResponse.ok("Reply saved successfully",
                questionService.replyToQuestion(questionId, request));
    }
}
