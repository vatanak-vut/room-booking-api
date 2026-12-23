package com.scholarar.roombooking.auth.dto;

import java.time.OffsetDateTime;

public record LoginResponse(String token, OffsetDateTime expiresAt) {
}
