package com.anush.hamrospace.question.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.question.entity.ListingQuestion;

public interface ListingQuestionRepository extends AbstractRepository<ListingQuestion> {

    @EntityGraph(attributePaths = {"listing", "author", "author.profile", "repliedBy", "repliedBy.profile"})
    Page<ListingQuestion> findByListingIdAndDeletedAtIsNull(UUID listingId, Pageable pageable);

    @EntityGraph(attributePaths = {"listing", "author", "author.profile", "repliedBy", "repliedBy.profile"})
    Optional<ListingQuestion> findByIdAndDeletedAtIsNull(UUID id);

    @Override
    @EntityGraph(attributePaths = {"listing", "author", "author.profile", "repliedBy", "repliedBy.profile"})
    Page<ListingQuestion> findAll(Specification<ListingQuestion> spec, Pageable pageable);
}
