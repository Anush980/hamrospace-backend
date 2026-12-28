# Plan: Align Flutter Listing Wizard with Backend Metadata

## Goal

Make the Add/Edit listing wizard fetch and render only backend-supported specifications, and keep submitted payloads aligned with backend validation.

## Changes

- Use `listingFormConfigProvider(listingTypeId)` as the source of truth for rendered spec fields instead of hard-coded room/land fields.
- Render spec inputs dynamically from `FormSpecification` (code, name, inputType, unit, options, required, highlight).
- For LAND listings, submit `land_area` already converted? Backend now converts `land_area` + `land_unit` to square feet; frontend should submit both and display backend-returned canonical value.
- Remove unsupported/hard-coded specs not present in backend config; do not send specs not allowed for the selected listing type.
- For `land_unit`, default to `Sq. Ft.` after backend normalization and display accordingly.
- Align mock listing types/form config with backend seed (types, specs, units, options).
- Add tests for form config rendering and payload generation.

## Validation

- Flutter tests for add_listing_screen payload.
- Manual smoke: create/edit ROOM and LAND listings.
- Compare submitted JSON with backend validation.
