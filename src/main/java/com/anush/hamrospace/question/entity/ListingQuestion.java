package com.anush.hamrospace.question.entity;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.user.entity.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * A public question asked on a listing, optionally answered by the listing host.
 *
 * <p>One question carries at most one reply (a single reply per question, editable by the host).
 * Soft deletion uses the inherited {@code deleted_at} plus {@code deleted_by} for the audit trail;
 * a reply can be removed on its own through {@code reply_deleted_at}/{@code reply_deleted_by}.</p>
 */
@Entity
@Table(name = "listing_questions", indexes = {
        @Index(name = "idx_listing_questions_listing", columnList = "listing_id"),
        @Index(name = "idx_listing_questions_author", columnList = "author_id"),
        @Index(name = "idx_listing_questions_created_at", columnList = "created_at")
})
@Getter
@Setter
public class ListingQuestion extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false)
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false)
    private User author;

    @Column(name = "question_text", nullable = false, columnDefinition = "TEXT")
    private String questionText;

    @Column(name = "reply_text", columnDefinition = "TEXT")
    private String replyText;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "replied_by")
    private User repliedBy;

    @Column(name = "replied_at")
    private Instant repliedAt;

    /** Set when an admin removes the host reply without deleting the question itself. */
    @Column(name = "reply_deleted_at")
    private Instant replyDeletedAt;

    @Column(name = "reply_deleted_by")
    private UUID replyDeletedBy;

    /** Who soft-deleted the question (the author or an admin). */
    @Column(name = "deleted_by")
    private UUID deletedBy;

    public boolean isAnswered() {
        return replyText != null && replyDeletedAt == null;
    }

    public void applyReply(User replier, String text) {
        this.replyText = text;
        this.repliedBy = replier;
        this.repliedAt = Instant.now();
        this.replyDeletedAt = null;
        this.replyDeletedBy = null;
    }

    public void removeReply(UUID removedBy) {
        this.replyText = null;
        this.repliedBy = null;
        this.repliedAt = null;
        this.replyDeletedAt = Instant.now();
        this.replyDeletedBy = removedBy;
    }
}
