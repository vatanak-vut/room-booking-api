package com.scholarar.roombooking.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.auth.dto.LoginRequest;
import com.scholarar.roombooking.auth.dto.LoginResponse;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.user.EmailProperties;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// Case numbers match the 4.1a test list. "Now" is Tue 22 Dec 2026 09:00 Phnom Penh.
@Import({AuthService.class, LoginLimiter.class, JwtService.class, SecurityConfig.class, AuthServiceIT.FixedClock.class})
@EnableConfigurationProperties({AuthProperties.class, LoginLimitProperties.class, EmailProperties.class})
// No domain list: a developer's own .env can't change these tests
@TestPropertySource(properties = {
        "auth.jwt-secret=test-secret-that-is-at-least-32-characters-long",
        "auth.email.allowed-domains="})
class AuthServiceIT extends AbstractPostgresIT {

    private static final ZoneId PHNOM_PENH = ZoneId.of("Asia/Phnom_Penh");
    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 12, 22, 9, 0, 0, 0, PHNOM_PENH);

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW.toInstant(), PHNOM_PENH);
        }
    }

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        users.save(new User("Admin", "admin@example.com", passwordEncoder.encode("correct-password"), Role.ADMIN));

        User inactive = new User("Sok", "sok@example.com", passwordEncoder.encode("correct-password"), Role.MEMBER);
        inactive.setActive(false);
        users.save(inactive);
    }

    @Test
    @DisplayName("1. Correct email and password: token, expires 30 days from now (A24)")
    void correctLogin() {
        LoginResponse response = authService.login(new LoginRequest("admin@example.com", "correct-password"));

        assertThat(response.token()).isNotBlank();
        assertThat(response.expiresAt()).isEqualTo(NOW.plusDays(30).toOffsetDateTime());
    }

    @Test
    @DisplayName("2. Email in different case still logs in (A40)")
    void emailCaseIgnored() {
        LoginResponse response = authService.login(new LoginRequest("  Admin@Example.COM ", "correct-password"));

        assertThat(response.token()).isNotBlank();
    }

    @Test
    @DisplayName("3 and 4. Wrong password and unknown email: same error, same message")
    void wrongPasswordAndUnknownEmailLookTheSame() {
        ApiException wrongPassword = loginFails("admin@example.com", "wrong-password");
        ApiException unknownEmail = loginFails("nobody@example.com", "correct-password");

        assertThat(wrongPassword.getCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        assertThat(unknownEmail.getCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        assertThat(unknownEmail.getMessage()).isEqualTo(wrongPassword.getMessage());
    }

    @Test
    @DisplayName("5. Inactive user with correct password: INVALID_CREDENTIALS (A14)")
    void inactiveUserRefused() {
        ApiException error = loginFails("sok@example.com", "correct-password");

        assertThat(error.getCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
    }

    private ApiException loginFails(String email, String password) {
        return catchThrowableOfType(ApiException.class,
                () -> authService.login(new LoginRequest(email, password)));
    }
}
