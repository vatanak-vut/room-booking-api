package com.scholarar.roombooking.auth;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// auth.login-limit.* in application.yml (A71)
@Validated
@ConfigurationProperties(prefix = "auth.login-limit")
public record LoginLimitProperties(@Positive int maxAttempts, @NotNull Duration blockTime) {
}
