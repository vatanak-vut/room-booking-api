package com.scholarar.roombooking.room;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RoomRepository extends JpaRepository<Room, Long> {

    boolean existsByNameIgnoreCase(String name);

    // Renaming: is the new name used by another room?
    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    Page<Room> findByActive(boolean active, Pageable pageable);

    List<Room> findByActiveTrueOrderByName();

    // Same overlap rule as findOverlaps: touching bookings don't clash
    @Query("""
            select r from Room r
            where r.active = true
              and r.capacity >= :attendees
              and not exists (
                  select 1 from Booking b
                  where b.room = r
                    and b.status in (PENDING, APPROVED)
                    and b.startAt < :endAt
                    and b.endAt > :startAt)
            order by r.name
            """)
    List<Room> findAvailable(OffsetDateTime startAt, OffsetDateTime endAt, int attendees);
}
