package com.scholarar.roombooking.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.scholarar.roombooking.user.Role;

// Case numbers match the 4.1a test list.
class JwtServiceTest {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");
    private static final String SECRET = "test-secret-that-is-at-least-32-characters-long";

    // Fixed "now": Tue 22 Dec 2026, 09:00 Phnom Penh.
    private static final Instant NOW_INSTANT =
            ZonedDateTime.of(2026, 12, 22, 9, 0, 0, 0, PHNOM_PENH).toInstant();
    private static final Clock NOW = Clock.fixed(NOW_INSTANT, PHNOM_PENH);

    private final SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");

    private final JwtService jwtService = new JwtService(
            NimbusJwtEncoder.withSecretKey(key).build(),
            new AuthProperties(SECRET, Duration.ofHours(8)),
            NOW);

    @Test
    void case6_tokenHoldsUserIdRoleAndExpiresAfter8Hours() {
        JwtService.IssuedToken issued = jwtService.issue(42L, Role.ADMIN);

        Jwt jwt = decoderAt(NOW).decode(issued.token());

        assertEquals("42", jwt.getSubject());
        assertEquals("ADMIN", jwt.getClaimAsString("role"));
        assertEquals(NOW_INSTANT, jwt.getIssuedAt());
        assertEquals(NOW_INSTANT.plus(Duration.ofHours(8)), jwt.getExpiresAt());
        assertEquals(jwt.getExpiresAt(), issued.expiresAt());
    }

    // The decoder checks expiry against our fixed clock, not the real time.
    private NimbusJwtDecoder decoderAt(Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTimestampValidator validator = new JwtTimestampValidator();
        validator.setClock(clock);
        decoder.setJwtValidator(validator);
        return decoder;
    }
}
