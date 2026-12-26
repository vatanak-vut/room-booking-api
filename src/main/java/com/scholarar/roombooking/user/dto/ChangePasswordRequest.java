package com.scholarar.roombooking.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// UserService checks the minimum length, like in CreateUserRequest
public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank @Size(max = 72) String newPassword) {
}
