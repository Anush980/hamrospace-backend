# HamroSpace Backend Architecture Review and Refactor Plan

## Verdict

The codebase is mostly layered and DTO-bound. Controllers are thin, service interfaces expose DTOs, repositories are DB-only, and MapStruct is used for entity/DTO mapping. No builder is needed; records work with MapStruct.

The main gaps are:

1. Two services still build JPA `Specification` predicates inline (`AdminListingServiceImpl`, `ReviewServiceImpl`).
2. Recommendation `best_match` and `nearest` load all matches, score/sort/paginate in Java, and use Haversine instead of doing spatial work in PostGIS.
3. There are no PostGIS extension or GiST index migrations; spatial queries rely on an externally configured database.
4. Schema changes are manual SQL; there is no Flyway/Liquibase, and dev uses `ddl-auto=update` while prod uses `validate`.
5. Some mapper logic contains business rules (`BookingMapper.isContactRevealed`), and `BookingServiceImpl` is very large.

## Current findings

| Area | Verdict | Evidence | Issue |
|---|---|---|---|
| Controllers | Mostly compliant | `ListingController`, `BookingController`, admin controllers take/return DTOs; no entity params/returns; no business logic | None material |
| Services | Mostly compliant | Use cases, transactions, orchestration, mapping, repository calls | Inline specs in `AdminListingServiceImpl:170-196` and `ReviewServiceImpl:94-97`; `RecommendationServiceImpl:82-120` loads all rows and paginates in memory; `BookingServiceImpl` is very large |
| Repositories | Compliant | Spring Data interfaces plus `@Query`; no business logic; no `EntityManager`/`JdbcTemplate` | `AbstractRepository` intentionally exposes `JpaSpecificationExecutor`; acceptable |
| DTOs / mapping | Mostly compliant | API boundaries use DTOs; entities stay internal; all mapper interfaces are MapStruct | `BookingMapper.isContactRevealed` is a business rule; several services assemble response objects manually (acceptable for calculated/composite data) |
| Specifications | Mostly compliant | Separate specs exist for listing, booking, home service, amenity, admin review, admin user | `AdminListingServiceImpl` and `ReviewServiceImpl` build specs inline; `RecommendationServiceImpl` uses a spec but does filtering/sorting/paging in memory |
| PostGIS / Haversine | Partial | `ListingSpecification` and `HomeServiceSpecification` use `st_distancesphere`; `HomeServiceRepository` projects `ST_DistanceSphere`; recommendation uses `GeoDistance` Haversine | No GiST indexes or `CREATE EXTENSION postgis` migration; `st_distancesphere` may not be index-assisted; formula inconsistency; recommendation still does distance/order/sort in Java |
| Schema / migrations | Needs improvement | Dev `ddl-auto=update`, prod `validate`; manual SQL in `src/main/resources/db`; no Flyway/Liquibase | Not reproducible/versioned; spatial setup is manual |

Important current behavior to preserve or decide explicitly:

- Public listing search filters `active=true AND available=true` but not `status` (`ListingSpecification:38-45`). `PENDING` can remain public, `RENTED` remains active/available, while `REJECTED`/`SOLD` set `active=false`.
- `AdminListingServiceImpl.updateStatus` allows `RENTED` from `ACTIVE` but leaves `active=true`; `SOLD` sets `active=false`.
- `HomeServiceSpecification` orders by distance in SQL; `HomeServiceServiceImpl` uses a PostGIS distance projection for the page. The architecture doc is stale on this point.
- Listing `best_match`/`nearest` do DB radius filtering but Java scoring/order/pagination; `all` is DB-paginated.

## Target architecture

- Controller: HTTP, validation delegation, auth. No business logic, no entity exposure.
- Service: use cases, transactions, orchestration, policy calls. No `CriteriaBuilder`/`Specification` construction; map DTOs and entities with MapStruct.
- Repository: DB only. Spring Data derived queries/`@Query`; complex or high-performance queries in a dedicated query fragment/repository if needed.
- Specification: one per aggregate/search, in `*.specification`, composed by services. No business rules inside.
- DTO: all API request/response. Entities never cross controllers. Internal helpers may use entities, but module/service APIs should prefer DTOs.
- Mapping: MapStruct default. No builder required. Keep expression mappings minimal; extract policies.
- Spatial: all filter/order/distance in PostGIS using GiST-backed predicates; Haversine only if there is a concrete reason and it stays consistent.
- Migrations: Flyway/Liquibase; `ddl-auto=validate` everywhere; PostGIS extension and indexes in migrations.

## Work packages

### 1. Compliance fixes (low risk, do first)

- Create `admin/specification/AdminListingSpecification` and move `AdminListingServiceImpl.buildSpecification` into it. Keep admin filters (status, keyword) and soft-delete rule.
- Create `review/specification/ReviewSpecification` and move the inline predicate in `ReviewServiceImpl.getListingReviews`. If pagination is needed, add a `Page` repository method rather than using the existing `List` derived query.
- Decide the public listing status rule:
  - If only `ACTIVE` listings should be public, add `status = ACTIVE` to the public branch of `ListingSpecification`.
  - If `PENDING` should be visible, document it and add a test. Currently the behavior looks unintentional.
  - Add a regression test for `PENDING`, `RENTED`, `REJECTED`, `SOLD`.
- Add Flyway (or Liquibase) with a baseline migration including `CREATE EXTENSION IF NOT EXISTS postgis`, geometry columns, and GiST indexes:
  - `CREATE INDEX ... USING GIST (coordinates) ON listing;`
  - `CREATE INDEX ... USING GIST (location) ON home_services;`
  - Consider `ST_DWithin`/geography or `<->` for index-assisted queries; verify with `EXPLAIN`.
- Set `ddl-auto=validate` in every environment; keep dev `update` only as a local convenience or remove it.
- Update stale docs: `docs/project-architecture-and-recommendations.md` says home services use in-memory sorting; current code orders in SQL. Also document the actual booking accept/confirm status behavior.

### 2. Recommendation and spatial performance

- Add a dedicated query component, e.g. `ListingQueryRepository` or a repository fragment, with:
  - a paged search method using `Specification` + `Pageable`;
  - a nearest method using `ST_DWithin`/`ST_DistanceSphere` and `ORDER BY distance` with `Pageable`.
- Rewrite `RecommendationServiceImpl.bestMatch` as a bounded two-phase query:
  1. DB candidate retrieval (radius/type/amenities/price, optionally a limit).
  2. Score the candidate page in `BestMatchScorer`, then paginate.
  Add a hard candidate cap and a clear behavior when exceeded.
- Rewrite `nearest` to retrieve and order by PostGIS distance in the database; remove in-memory Haversine sorting. Use Haversine only if the product requires a different formula, and document why.
- Ensure the distance formula used for filtering, ordering, and response values is consistent. Prefer one PostGIS expression; avoid mixing `st_distancesphere` and Haversine.
- Add `EXPLAIN` checks and a performance/integration test that the radius query can use the spatial index (or at least is not a full scan at scale).
- Keep `all` mode DB-paginated; do not regress it.

### 3. Mapper and service cleanup

- Extract `BookingContactRevealPolicy` (or similar) and use it from `BookingMapper`; remove the business rule from the mapper.
- Reduce expression-heavy mappings in `BookingMapper`/`ListingMapper`; prefer named mapper methods or `@Context` components for image URLs and snapshots.
- Keep manual DTO construction only for genuinely calculated/composite responses (cancellation previews, settlements, form config). Use MapStruct for pure entity/DTO mapping.
- Consider splitting `BookingServiceImpl` into lifecycle, pricing/fee, cancellation/refund, and settlement services with a small facade if it continues growing. This is optional and should not change behavior.
- `ListingServiceImpl` is acceptable; do not split unless it grows.

### 4. Architecture enforcement

- Add ArchUnit tests (or equivalent) for:
  - controllers do not depend on entities and only accept/return DTOs;
  - services do not construct `Specification`/`CriteriaBuilder` predicates;
  - repositories contain no business logic;
  - response DTOs do not import entities.
- Add API/integration tests for listing status visibility, recommendation pagination, contact reveal, and PostGIS distance ordering.
- Run the existing test suite plus Bruno/API regression before and after changes.

## Recommended defaults

- Keep MapStruct; do not introduce Lombok builders just for DTOs.
- Keep Spring Data Specifications; do not add QueryDSL yet.
- Keep entities internal; do not over-DTO internal helpers.
- Use PostGIS for all spatial database operations; keep Haversine only as an explicit fallback.
- Stage the work: package 1 and 2 first, then 3, then 4.

## Validation

- `mvn test` and targeted integration tests.
- API regression: create/list/update/toggle/resubmit/delete, admin status/verified/active, booking request/accept/confirm/contact reveal.
- Performance: seed data, `EXPLAIN` plans, memory usage for `best_match`, pagination correctness.
- Migration: run baseline on staging, start with `ddl-auto=validate`, verify indexes and extension.
