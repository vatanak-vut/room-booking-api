package com.scholarar.roombooking.user.dto;

import com.scholarar.roombooking.user.Role;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Null means "don't change". No email field: it can't change (A44)
public record UpdateUserRequest(
        @Size(max = 100) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String fullName,
        Role role,
        Boolean active) {
}
