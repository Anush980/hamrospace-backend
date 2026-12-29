package com.anush.hamrospace.booking.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.enums.SettlementStatus;
import com.anush.hamrospace.common.repository.AbstractRepository;

public interface BookingRepository extends AbstractRepository<Booking> {

    Optional<Booking> findByIdAndGuestIdAndDeletedAtIsNull(UUID bookingId, UUID userId);

    Optional<Booking> findByIdAndListingHostIdAndDeletedAtIsNull(UUID bookingId, UUID hostId);

    boolean existsByListingIdAndMoveInDateAndStatusIn(UUID listingId, Instant moveInDate,Collection<BookingStatus> statuses);

    boolean existsByListingIdAndStatusIn(UUID listingId, Collection<BookingStatus> statuses);

    boolean existsByListingIdAndGuestIdAndStatusInAndDeletedAtIsNull(UUID listingId, UUID guestId, Collection<BookingStatus> statuses);

    @Override
    @EntityGraph(attributePaths = { "guest", "guest.profile", "listing", "listing.host" })
    Page<Booking> findAll(Specification<Booking> spec, Pageable pageable);

    Page<Booking> findByListingHostIdAndDeletedAtIsNullAndStatusIn(UUID hostId, Collection<BookingStatus> statuses, Pageable pageable);

   List<Booking> findByStatusAndPaymentDueAtBefore(BookingStatus status, Instant now);

    Page<Booking> findByDeletedAtIsNullAndBookingFeeStatus(BookingFeeStatus status, Pageable pageable);

    @Query("select b from Booking b where b.deletedAt is null and (b.guestRefundStatus in :statuses or b.hostPayoutStatus in :statuses) order by b.updatedAt desc")
    Page<Booking> findSettlements(@Param("statuses") Collection<SettlementStatus> statuses, Pageable pageable);

    long countByStatusAndDeletedAtIsNull(com.anush.hamrospace.booking.enums.BookingStatus status);
}
