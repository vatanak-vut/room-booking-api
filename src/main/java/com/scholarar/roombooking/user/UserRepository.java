package com.scholarar.roombooking.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    // Pass an email already normalized with User.normalizeEmail
    Optional<User> findByEmail(String email);
}
