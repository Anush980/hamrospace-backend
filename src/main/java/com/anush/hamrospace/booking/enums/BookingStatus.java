package com.anush.hamrospace.booking.enums;

public enum BookingStatus {
    /** Monthly rental request waiting for the host to accept. */
    REQUESTED,
    /** Host accepted a monthly request; guest must pay within the payment window. */
    ACCEPTED,
    /** Booking fee paid online; booking is secured. */
    PAID,
    /** Legacy/current direct-booking status before payment. */
    PENDING,
    /** Legacy confirmed status. */
    CONFIRMED,
    CHECKED_IN,
    COMPLETED,
    REJECTED,
    EXPIRED,
    CANCELLED,
    NO_SHOW
}
