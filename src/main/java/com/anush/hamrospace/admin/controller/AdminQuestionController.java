package com.anush.hamrospace.admin.controller;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.admin.dto.request.AdminQuestionFilterRequest;
import com.anush.hamrospace.admin.service.AdminQuestionService;
import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.question.dto.response.QuestionResponse;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.ADMIN + ApiPath.QUESTION)
@PreAuthorize("hasRole('ADMIN')")
public class AdminQuestionController {

    private final AdminQuestionService adminQuestionService;

    @GetMapping("")
    @Operation(summary = "List listing questions and replies for moderation")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<QuestionResponse>> getQuestions(
            @Valid AdminQuestionFilterRequest filter,
            @Valid PaginationRequest page) {
        return ApiResponse.ok("Questions fetched successfully",
                adminQuestionService.getQuestions(filter, page));
    }

    @DeleteMapping(ApiPath.ID)
    @Operation(summary = "Soft-delete a listing question")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<QuestionResponse> deleteQuestion(@PathVariable("id") UUID questionId) {
        return ApiResponse.ok("Question deleted successfully",
                adminQuestionService.deleteQuestion(questionId));
    }

    @DeleteMapping(ApiPath.ID + "/reply")
    @Operation(summary = "Remove only the host reply from a question")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<QuestionResponse> deleteReply(@PathVariable("id") UUID questionId) {
        return ApiResponse.ok("Reply removed successfully",
                adminQuestionService.deleteReply(questionId));
    }
}
