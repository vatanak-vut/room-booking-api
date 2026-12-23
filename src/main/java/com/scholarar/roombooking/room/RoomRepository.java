package com.scholarar.roombooking.room;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomRepository extends JpaRepository<Room, Long> {

    boolean existsByNameIgnoreCase(String name);

    // Renaming: is the new name used by another room?
    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    Page<Room> findByActive(boolean active, Pageable pageable);
}
