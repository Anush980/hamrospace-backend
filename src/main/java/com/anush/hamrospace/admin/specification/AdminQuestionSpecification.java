package com.anush.hamrospace.admin.specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import com.anush.hamrospace.admin.dto.request.AdminQuestionFilterRequest;
import com.anush.hamrospace.question.entity.ListingQuestion;

import jakarta.persistence.criteria.Predicate;

public final class AdminQuestionSpecification {

    private AdminQuestionSpecification() {
    }

    public static Specification<ListingQuestion> buildSpecification(AdminQuestionFilterRequest filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (filter != null) {
                if (filter.listingId() != null) {
                    predicates.add(cb.equal(root.get("listing").get("id"), filter.listingId()));
                }
                if (filter.authorId() != null) {
                    predicates.add(cb.equal(root.get("author").get("id"), filter.authorId()));
                }
                // No deleted filter -> show everything, deleted rows included.
                if (filter.deleted() != null) {
                    predicates.add(filter.deleted()
                            ? cb.isNotNull(root.get("deletedAt"))
                            : cb.isNull(root.get("deletedAt")));
                }
                if (filter.answered() != null) {
                    Predicate hasReply = cb.isNotNull(root.get("replyText"));
                    Predicate replyRemoved = cb.isNotNull(root.get("replyDeletedAt"));
                    predicates.add(filter.answered()
                            ? cb.and(hasReply, cb.isNull(root.get("replyDeletedAt")))
                            : cb.or(cb.isNull(root.get("replyText")), replyRemoved));
                }
                if (StringUtils.hasText(filter.keyword())) {
                    String pattern = "%" + filter.keyword().trim().toLowerCase(Locale.ROOT) + "%";
                    predicates.add(cb.or(
                            cb.like(cb.lower(root.get("questionText")), pattern),
                            cb.like(cb.lower(root.get("replyText")), pattern)));
                }
            }

            return predicates.isEmpty() ? cb.conjunction() : cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
