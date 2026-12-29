package com.anush.hamrospace.question.enums;

/** Lifecycle state of a listing question, derived from its soft-delete and reply fields. */
public enum QuestionStatus {
    /** Published and still waiting for the host. */
    OPEN,
    /** Published and answered by the listing host. */
    ANSWERED,
    /** Soft-deleted by its author or an admin (visible to admins only). */
    DELETED
}
