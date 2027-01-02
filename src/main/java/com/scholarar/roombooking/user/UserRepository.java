package com.scholarar.roombooking.user;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, Long> {

    // Pass an email already normalized with User.normalizeEmail
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Page<User> findByPending(boolean pending, Pageable pageable);

    Page<User> findByActiveAndPendingFalse(boolean active, Pageable pageable);

    long countByPendingTrue();

    // One statement, so an account approved at the same moment is never deleted
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from User u where u.id = :id and u.pending = true")
    int deleteWaiting(Long id);

    // Used by the last-admin rule (A43)
    long countByRoleAndActiveTrue(Role role);
}
