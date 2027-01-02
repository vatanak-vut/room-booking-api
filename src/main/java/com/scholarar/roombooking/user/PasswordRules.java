package com.scholarar.roombooking.user;

import java.nio.charset.StandardCharsets;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;

// The same limits for every new password (A42)
final class PasswordRules {

    // BCrypt's own limit, counted in bytes: one Khmer letter is 3
    private static final int MAX_BYTES = 72;

    private PasswordRules() {
    }

    static void check(String password, int minLength) {
        if (password.length() < minLength) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "Password must be at least " + minLength + " characters.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Password is too long. Use a shorter one.");
        }
    }
}
