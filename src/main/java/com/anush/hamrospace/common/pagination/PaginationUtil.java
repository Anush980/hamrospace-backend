package com.anush.hamrospace.common.pagination;

import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.anush.hamrospace.core.exception.http.BadRequestException;

import lombok.experimental.UtilityClass;

@UtilityClass
public class PaginationUtil {

    /** Never let a client sort on an arbitrary JPA property (PropertyReferenceException). */
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id", "createdAt", "updatedAt", "title", "slug", "rent", "status",
            "available", "verified", "moveInDate", "monthlyRent", "bookingFeeAmount",
            "email", "rating");

    public Pageable of(PaginationRequest request) {

        int page = page(request.getPageNumber());
        int size = size(request.getPageSize());

        Sort sort = sort(request.getSortBy(), request.getSortDirection());

        return PageRequest.of(page, size, sort);
    }

    /** Strict validation for endpoints that must reject unsupported sort values with 400. */
    public void validate(PaginationRequest request) {
        if (request == null) {
            return;
        }
        String sortBy = request.getSortBy();
        if (sortBy != null && !sortBy.isBlank() && !ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new BadRequestException("Unsupported sortBy field: " + sortBy);
        }
        String direction = request.getSortDirection();
        if (direction != null && !direction.isBlank()
                && !"asc".equalsIgnoreCase(direction) && !"desc".equalsIgnoreCase(direction)) {
            throw new BadRequestException("Unsupported sortDirection: " + direction + " (use asc or desc)");
        }
    }

    public Pageable of(int page, int size) {
        return PageRequest.of(page, size(page));
    }

    public Pageable of(int page, int size, String sortBy, String direction) {
        return PageRequest.of(page, size(size), sort(sortBy, direction));
    }

    // helpers

    private int page(Integer pageNumber) {
        return (pageNumber == null || pageNumber < 0)
                ? PaginationConfig.DEFAULT_PAGE_NUMBER
                : pageNumber;
    }

    private int size(Integer pageSize) {
        if (pageSize == null || pageSize < 1)
            return PaginationConfig.DEFAULT_PAGE_SIZE;

        return Math.min(pageSize, PaginationConfig.MAX_PAGE_SIZE);
    }

    private Sort sort(String sortBy, String direction) {

        String field = (sortBy != null && ALLOWED_SORT_FIELDS.contains(sortBy))
                ? sortBy
                : PaginationConfig.DEFAULT_SORT_FIELD;

        boolean isDesc = "desc".equalsIgnoreCase(direction);

        return isDesc
                ? Sort.by(field).descending()
                : Sort.by(field).ascending();
    }
}