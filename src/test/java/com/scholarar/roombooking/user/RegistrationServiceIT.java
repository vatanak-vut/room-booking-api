package com.scholarar.roombooking.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.auth.AuthProperties;
import com.scholarar.roombooking.auth.AuthService;
import com.scholarar.roombooking.auth.JwtService;
import com.scholarar.roombooking.auth.LoginLimitProperties;
import com.scholarar.roombooking.auth.LoginLimiter;
import com.scholarar.roombooking.auth.SecurityConfig;
import com.scholarar.roombooking.auth.TestTokens;
import com.scholarar.roombooking.auth.dto.LoginRequest;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.user.dto.RegisterRequest;
import com.scholarar.roombooking.user.dto.UpdateUserRequest;
import com.scholarar.roombooking.user.dto.UserResponse;

// Case numbers match the registration test list (A78). Here, 2 requests may wait.
@Import({RegistrationService.class, UserService.class, AuthService.class, LoginLimiter.class, JwtService.class,
        SecurityConfig.class, RegistrationServiceIT.FixedClock.class})
@EnableConfigurationProperties({AuthProperties.class, LoginLimitProperties.class, EmailProperties.class,
        FirstAdminProperties.class, RegistrationProperties.class})
@TestPropertySource(properties = {
        "auth.jwt-secret=" + TestTokens.SECRET,
        "auth.email.allowed-domains=example.com",
        "auth.first-admin.min-password-length=8",
        "auth.registration.max-waiting=2",
        // All database tests share one PostgreSQL, which allows 100 connections
        "spring.datasource.hikari.maximum-pool-size=2"})
class RegistrationServiceIT extends AbstractPostgresIT {

    private static final String PASSWORD = "my-password";

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-28T03:00:00Z"), ZoneId.of("Asia/Phnom_Penh"));
        }
    }

    @Autowired
    private RegistrationService registration;

    @Autowired
    private UserService userService;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User admin;

    @BeforeEach
    void setUp() {
        admin = users.save(new User("Admin", "admin@example.com", passwordEncoder.encode("admin-password"), Role.ADMIN));
    }

    @Test
    @DisplayName("1. Register -> saved as waiting, not active, MEMBER, with a hashed password")
    void register() {
        registration.register(new RegisterRequest(" Dara Sok ", " Dara@Example.com ", PASSWORD));

        User dara = users.findByEmail("dara@example.com").orElseThrow();
        assertThat(dara.getFullName()).isEqualTo("Dara Sok");
        assertThat(dara.isPending()).isTrue();
        assertThat(dara.isActive()).isFalse();
        assertThat(dara.getRole()).isEqualTo(Role.MEMBER);
        assertThat(passwordEncoder.matches(PASSWORD, dara.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("3. Email domain not allowed -> EMAIL_DOMAIN_NOT_ALLOWED, nobody saved")
    void otherDomain() {
        assertRefused(() -> registration.register(new RegisterRequest("Dara", "dara@other.com", PASSWORD)),
                ErrorCode.EMAIL_DOMAIN_NOT_ALLOWED);
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("4. Password too short, or over 72 bytes -> VALIDATION_FAILED, nobody saved")
    void badPassword() {
        for (String password : new String[] {"short", "ក".repeat(30)}) {
            assertRefused(() -> registration.register(new RegisterRequest("Dara", "dara@example.com", password)),
                    ErrorCode.VALIDATION_FAILED);
        }
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("5. Email already has an account -> same answer, and the account does not change")
    void existingEmail() {
        registration.register(new RegisterRequest("Stranger", "ADMIN@example.com", PASSWORD));

        assertThat(users.count()).isEqualTo(1);
        User same = users.findByEmail("admin@example.com").orElseThrow();
        assertThat(same.getFullName()).isEqualTo("Admin");
        assertThat(same.isActive()).isTrue();
        assertThat(passwordEncoder.matches("admin-password", same.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("6. The most requests are already waiting -> REGISTRATION_CLOSED, also for an email with an account")
    void tooManyWaiting() {
        registerDara();
        registration.register(new RegisterRequest("Bora", "bora@example.com", PASSWORD));

        assertRefused(() -> registration.register(new RegisterRequest("Chan", "chan@example.com", PASSWORD)),
                ErrorCode.REGISTRATION_CLOSED);
        // A different answer here would tell a stranger that the account exists
        assertRefused(() -> registration.register(new RegisterRequest("Admin", "admin@example.com", PASSWORD)),
                ErrorCode.REGISTRATION_CLOSED);
    }

    @Test
    @DisplayName("7. Waiting, right password -> ACCOUNT_PENDING")
    void waitingCannotLogIn() {
        registerDara();

        assertRefused(() -> login(PASSWORD), ErrorCode.ACCOUNT_PENDING);
    }

    @Test
    @DisplayName("8. Waiting, wrong password -> INVALID_CREDENTIALS, like any account")
    void waitingWrongPassword() {
        registerDara();

        assertRefused(() -> login("wrong-password"), ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    @DisplayName("9. Approve -> can log in, and is no longer waiting")
    void approve() {
        User dara = registerDara();

        userService.update(dara.getId(), new UpdateUserRequest(null, null, true));

        assertThat(login(PASSWORD)).isNotBlank();
        assertThat(userService.waiting(Pageable.unpaged()).content()).isEmpty();
        assertThat(userService.list(null, Pageable.unpaged()).content())
                .extracting(UserResponse::email).contains("dara@example.com");
    }

    @Test
    @DisplayName("10. Reject -> the request is deleted, and the email can register again")
    void reject() {
        User dara = registerDara();

        userService.reject(dara.getId());

        assertThat(users.findByEmail("dara@example.com")).isEmpty();
        assertThat(registerDara().isPending()).isTrue();
    }

    @Test
    @DisplayName("11. Reject an account that is not waiting -> USER_NOT_WAITING, unknown id -> NOT_FOUND")
    void rejectNormalAccount() {
        assertRefused(() -> userService.reject(admin.getId()), ErrorCode.USER_NOT_WAITING);
        assertRefused(() -> userService.reject(9999L), ErrorCode.NOT_FOUND);
        assertThat(users.existsByEmail("admin@example.com")).isTrue();
    }

    @Test
    @DisplayName("12. A switched-off account is in the normal list, a waiting one only in the waiting list")
    void switchedOffIsNotWaiting() {
        User sok = new User("Sok", "sok@example.com", "hash", Role.MEMBER);
        sok.setActive(false);
        users.save(sok);
        registerDara();

        assertThat(userService.waiting(Pageable.unpaged()).content())
                .extracting(UserResponse::email).containsExactly("dara@example.com");
        assertThat(userService.list(false, Pageable.unpaged()).content())
                .extracting(UserResponse::email).containsExactly("sok@example.com");
        assertThat(userService.list(null, Pageable.unpaged()).content())
                .extracting(UserResponse::email).containsExactlyInAnyOrder("admin@example.com", "sok@example.com");
    }

    private User registerDara() {
        registration.register(new RegisterRequest("Dara", "dara@example.com", PASSWORD));
        return users.findByEmail("dara@example.com").orElseThrow();
    }

    private String login(String password) {
        return authService.login(new LoginRequest("dara@example.com", password)).token();
    }

    private static void assertRefused(ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOf(ApiException.class).extracting("code").isEqualTo(code);
    }
}
