# Plan: Allow Listing Minimum Stay Months to Be 0

## Goal

Allow a listing's `minStayMonths` to be `0` (no minimum stay) in create/update flows, DTO validation, and entity default.

## Changes

- `listing/dto/request/ListingCreateRequest.java`: change `@Min(value = 1, ...)` to `@Min(value = 0, message = "Minimum stay months must be 0 or greater")`.
- `listing/dto/request/ListingUpdateRequest.java`: same validation change.
- `listing/entity/Listing.java`: change default `private Integer minStayMonths = 1;` to `0` (or remove default if null-handling is preferred; keep nullable).
- Keep service/mapper logic unchanged; no business rule depends on >= 1.
- Optional: update DevDataSeeder templates that set minStayMonths to keep intended values; no required change.

## Validation

- `mvn test`
- Add/update tests for create/update with `minStayMonths=0`.
