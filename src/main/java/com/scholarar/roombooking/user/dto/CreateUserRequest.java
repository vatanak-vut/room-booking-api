package com.scholarar.roombooking.user.dto;

import com.scholarar.roombooking.user.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// Minimum password length is a setting, so UserService checks it (A42); BCrypt reads only 72 bytes
public record CreateUserRequest(
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Email @Size(max = 150) String email,
        @NotBlank @Size(max = 72) String password,
        @NotNull Role role) {
}
