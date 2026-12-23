package com.scholarar.roombooking.auth;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Values live in application.yml (auth.*); the secret comes from .env (A33).
// @Validated: the app won't start with a missing or short secret (A38).
@Validated
@ConfigurationProperties(prefix = "auth")
public record AuthProperties(
        @NotNull @Size(min = 32) String jwtSecret,
        @NotNull Duration tokenLifetime
) {
}
