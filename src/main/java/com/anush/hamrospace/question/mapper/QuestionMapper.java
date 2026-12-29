package com.anush.hamrospace.question.mapper;

import org.springframework.stereotype.Component;

import com.anush.hamrospace.question.dto.response.QuestionResponse;
import com.anush.hamrospace.question.entity.ListingQuestion;
import com.anush.hamrospace.question.enums.QuestionStatus;
import com.anush.hamrospace.user.entity.Profile;
import com.anush.hamrospace.user.entity.User;

/** Maps Q&A entities to their public/admin response shape. */
@Component
public class QuestionMapper {

    public QuestionResponse toResponse(ListingQuestion question) {
        User author = question.getAuthor();
        User repliedBy = question.getRepliedBy();
        boolean answered = question.isAnswered();

        QuestionStatus status = question.getDeletedAt() != null
                ? QuestionStatus.DELETED
                : (answered ? QuestionStatus.ANSWERED : QuestionStatus.OPEN);

        return new QuestionResponse(
                question.getId(),
                question.getListing() != null ? question.getListing().getId() : null,
                question.getListing() != null ? question.getListing().getTitle() : null,
                author != null ? author.getId() : null,
                authorName(author),
                question.getQuestionText(),
                answered ? question.getReplyText() : null,
                answered && repliedBy != null ? repliedBy.getId() : null,
                answered ? fullName(repliedBy) : null,
                answered ? question.getRepliedAt() : null,
                answered,
                status,
                question.getDeletedBy(),
                question.getDeletedAt(),
                question.getCreatedAt(),
                question.getUpdatedAt());
    }

    /** Name used in notification copy; falls back to a neutral label for missing profiles. */
    public String authorName(User user) {
        String name = fullName(user);
        return name != null && !name.isBlank() ? name : "A guest";
    }

    private String fullName(User user) {
        if (user == null) {
            return null;
        }
        Profile profile = user.getProfile();
        return profile != null ? profile.getFullName() : null;
    }
}
