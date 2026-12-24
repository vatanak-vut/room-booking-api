package com.scholarar.roombooking.booking;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    // Same rule as the database constraint; excludeId skips the booking being edited (null for new ones)
    @Query("""
            select b from Booking b
            where b.room.id = :roomId
              and b.status in (PENDING, APPROVED)
              and b.startAt < :endAt
              and b.endAt > :startAt
              and (:excludeId is null or b.id <> :excludeId)
            order by b.startAt
            """)
    List<Booking> findOverlaps(Long roomId, OffsetDateTime startAt, OffsetDateTime endAt, Long excludeId);

    // Bookings still running or still to come ("ends after now"); used to deactivate a room (A18)
    List<Booking> findByRoomIdAndStatusInAndEndAtAfterOrderByStartAt(
            Long roomId, Collection<BookingStatus> statuses, OffsetDateTime now);
}
