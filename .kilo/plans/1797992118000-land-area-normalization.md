# Plan: Normalize Land Area to Square Feet

## Goal

When a LAND listing is created or updated, accept `land_area` with any supported `land_unit`, convert it to square feet on the backend, and store the canonical square-foot value. Frontend then displays/edits in square feet.

## Design

- Keep dynamic specs. `land_area` remains a NUMBER spec; `land_unit` remains a SELECT spec with options: `Ropani`, `Aana`, `Kattha`, `Dhur`, `Sq. Ft.`.
- In `ListingMetadataValidator.validateAndNormalize`, after normalizing all submitted specs:
  - If `land_area` is present and `land_unit` is present, convert `land_area` using a fixed factor map.
  - Store converted `land_area` as a BigDecimal in square feet.
  - Set `land_unit` to `Sq. Ft.` (or remove it) so the canonical unit is unambiguous.
  - If `land_unit` is missing, assume the submitted `land_area` is already square feet.
- Conversion factors (approximate, standard Nepali land units):
  - `Sq. Ft.` = 1
  - `Ropani` = 5476
  - `Aana` = 342.25
  - `Kattha` = 3645
  - `Dhur` = 182.25
- Reject unknown `land_unit` values with `BadRequestException`.
- Round converted values to a consistent scale (2 decimal places) using `RoundingMode.HALF_UP`.

## Affected Files

- `listing/service/ListingMetadataValidator.java`: add conversion logic and unit factor map.
- `core/seed/DevDataSeeder.java`: update `land_area` spec unit to `sq. ft.` (display only).
- Tests: `ListingMetadataValidatorTest.java` for conversion and invalid unit.

## Validation

- `mvn test`
- Test create/update LAND listing with each unit and verify stored `land_area` is square feet.
- Test missing `land_unit` assumes square feet.
- Test invalid `land_unit` returns 400.
