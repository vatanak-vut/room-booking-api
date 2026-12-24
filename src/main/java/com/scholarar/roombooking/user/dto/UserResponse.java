package com.scholarar.roombooking.user.dto;

import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;

// Never add the password hash here
public record UserResponse(Long id, String fullName, String email, Role role, boolean active) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole(), user.isActive());
    }
}
