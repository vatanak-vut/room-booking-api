package com.scholarar.roombooking.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.scholarar.roombooking.user.Role;

// Real signed tokens for web tests; SECRET matches @WithAppSecurity.
public final class TestTokens {

    public static final String SECRET = "test-secret-that-is-at-least-32-characters-long";

    private TestTokens() {
    }

    public static String valid(long userId, Role role) {
        return issue(SECRET, Clock.systemUTC(), userId, role);
    }

    // Issued 9 hours ago, so it expired 1 hour ago
    public static String expired(long userId, Role role) {
        return issue(SECRET, Clock.offset(Clock.systemUTC(), Duration.ofHours(-9)), userId, role);
    }

    public static String signedWith(String otherSecret, long userId, Role role) {
        return issue(otherSecret, Clock.systemUTC(), userId, role);
    }

    private static String issue(String secret, Clock clock, long userId, Role role) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var service = new JwtService(NimbusJwtEncoder.withSecretKey(key).build(),
                new AuthProperties(secret, Duration.ofHours(8)), clock);
        return service.issue(userId, role).token();
    }
}
