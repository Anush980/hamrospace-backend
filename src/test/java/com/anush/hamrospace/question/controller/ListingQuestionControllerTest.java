package com.anush.hamrospace.question.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.question.dto.request.QuestionAskRequest;
import com.anush.hamrospace.question.dto.request.QuestionReplyRequest;
import com.anush.hamrospace.question.dto.response.QuestionResponse;
import com.anush.hamrospace.question.enums.QuestionStatus;
import com.anush.hamrospace.question.service.ListingQuestionService;

class ListingQuestionControllerTest {

    private static final UUID LISTING_ID = UUID.randomUUID();
    private static final UUID QUESTION_ID = UUID.randomUUID();
    private static final UUID AUTHOR_ID = UUID.randomUUID();

    private ListingQuestionService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(ListingQuestionService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new ListingQuestionController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void publicListReturnsPageOfQuestions() throws Exception {
        when(service.getListingQuestions(eq(LISTING_ID), any(PaginationRequest.class)))
                .thenReturn(PageResponse.<QuestionResponse>builder()
                        .content(List.of(response("Is the room available from January?")))
                        .page(0).size(10).totalElements(1).totalPages(1)
                        .hasNext(false).hasPrevious(false)
                        .build());

        mockMvc.perform(get("/v1/listings/{listingId}/questions", LISTING_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content[0].questionText")
                        .value("Is the room available from January?"))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void askingWithTooShortTextIsRejected() throws Exception {
        mockMvc.perform(post("/v1/listings/{listingId}/questions", LISTING_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionText\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void askingWithValidBodyDelegates() throws Exception {
        when(service.askQuestion(eq(LISTING_ID), any(QuestionAskRequest.class)))
                .thenReturn(response("Is the room available from January?"));

        mockMvc.perform(post("/v1/listings/{listingId}/questions", LISTING_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionText\":\"Is the room available from January?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authorId").value(AUTHOR_ID.toString()));

        ArgumentCaptor<QuestionAskRequest> captor = ArgumentCaptor.forClass(QuestionAskRequest.class);
        verify(service).askQuestion(eq(LISTING_ID), captor.capture());
        assertThat(captor.getValue().questionText()).isEqualTo("Is the room available from January?");
    }

    @Test
    void nonHostReplyReturns403() throws Exception {
        when(service.replyToQuestion(eq(QUESTION_ID), any(QuestionReplyRequest.class)))
                .thenThrow(new AccessDeniedException("Only the listing host can reply to this question"));

        mockMvc.perform(post("/v1/questions/{questionId}/reply", QUESTION_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"replyText\":\"Only the host should be able to send this.\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void editingSomeoneElsesQuestionReturns403() throws Exception {
        when(service.updateQuestion(eq(QUESTION_ID), any()))
                .thenThrow(new AccessDeniedException("Only the author can edit this question"));

        mockMvc.perform(put("/v1/questions/{questionId}", QUESTION_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionText\":\"Trying to edit a question I do not own\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingQuestionReturns404() throws Exception {
        when(service.deleteQuestion(QUESTION_ID))
                .thenThrow(new ResourceNotFoundException("Question not found"));

        mockMvc.perform(delete("/v1/questions/{questionId}", QUESTION_ID))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingOwnQuestionReturnsOk() throws Exception {
        when(service.deleteQuestion(QUESTION_ID)).thenReturn(response("Is the room available?"));

        mockMvc.perform(delete("/v1/questions/{questionId}", QUESTION_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    private QuestionResponse response(String text) {
        return new QuestionResponse(
                QUESTION_ID, LISTING_ID, "Sunny room in Patan", AUTHOR_ID, "Asker Person",
                text, null, null, null, null, false, QuestionStatus.OPEN,
                null, null, Instant.now(), Instant.now());
    }
}
