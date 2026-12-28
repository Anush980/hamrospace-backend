package com.anush.hamrospace.listing.enums;

public enum BookingMode {
    /** Guest can book instantly without host approval. */
    DIRECT,
    /** Guest sends a request; host must accept before it is confirmed. */
    REQUEST,
    /** Guest sends an inquiry / visit request; no booking is created. */
    INQUIRY
}
