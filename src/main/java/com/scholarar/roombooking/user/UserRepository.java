package com.scholarar.roombooking.user;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    // Pass an email already normalized with User.normalizeEmail
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Page<User> findByActive(boolean active, Pageable pageable);

    // Used by the last-admin rule (A43)
    long countByRoleAndActiveTrue(Role role);
}
