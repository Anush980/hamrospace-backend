package com.anush.hamrospace.bookmark.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.anush.hamrospace.bookmark.service.BookmarkService;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;
import com.anush.hamrospace.listing.dto.response.ListingSummaryResponse;

class BookmarkControllerTest {

    private static final UUID LISTING_ID = UUID.randomUUID();

    private BookmarkService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(BookmarkService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new BookmarkController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void getMyBookmarksPassesPaginationAndReturnsPage() throws Exception {
        when(service.getMyBookmarks(any(PaginationRequest.class)))
                .thenReturn(PageResponse.<ListingSummaryResponse>builder()
                        .content(List.of())
                        .page(0)
                        .size(5)
                        .totalElements(0)
                        .totalPages(0)
                        .hasNext(false)
                        .hasPrevious(false)
                        .build());

        mockMvc.perform(get("/v1/bookmarks")
                .param("pageNumber", "0")
                .param("pageSize", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content").isArray());

        ArgumentCaptor<PaginationRequest> captor = ArgumentCaptor.forClass(PaginationRequest.class);
        verify(service).getMyBookmarks(captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(5);
    }

    @Test
    void getMyBookmarkIdsReturnsIds() throws Exception {
        when(service.getMyBookmarkIds()).thenReturn(List.of(LISTING_ID));

        mockMvc.perform(get("/v1/bookmarks/ids"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0]").value(LISTING_ID.toString()));
    }

    @Test
    void addBookmarkDelegatesListingId() throws Exception {
        mockMvc.perform(post("/v1/bookmarks/{listingId}", LISTING_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).addBookmark(eq(LISTING_ID));
    }

    @Test
    void removeBookmarkDelegatesListingId() throws Exception {
        mockMvc.perform(delete("/v1/bookmarks/{listingId}", LISTING_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).removeBookmark(eq(LISTING_ID));
    }
}
