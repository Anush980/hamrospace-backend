package com.anush.hamrospace.booking.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.repository.BookingRepository;

import lombok.RequiredArgsConstructor;

/**
 * Persists the EXPIRED transition of an overdue accepted booking in its own
 * transaction. Payment initiation throws a ConflictException right after
 * expiring the booking, and that outer transaction rolls back — so the status
 * change must be committed independently to survive.
 */
@Service
@RequiredArgsConstructor
public class BookingExpiryService {

    private final BookingRepository bookingRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markExpired(UUID bookingId) {
        bookingRepository.findById(bookingId).ifPresent(booking -> {
            if (booking.getStatus() == BookingStatus.ACCEPTED) {
                booking.setStatus(BookingStatus.EXPIRED);
                bookingRepository.save(booking);
            }
        });
    }
}
