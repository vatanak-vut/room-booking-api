package com.scholarar.roombooking.user;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.PositiveOrZero;

// auth.registration.* in application.yml (A78); 0 turns registration off
@Validated
@ConfigurationProperties(prefix = "auth.registration")
public record RegistrationProperties(@PositiveOrZero int maxWaiting) {
}
