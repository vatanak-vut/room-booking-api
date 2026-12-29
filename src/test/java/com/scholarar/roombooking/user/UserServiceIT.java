package com.scholarar.roombooking.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.TestPropertySource;

import com.scholarar.roombooking.AbstractPostgresIT;
import com.scholarar.roombooking.auth.AuthProperties;
import com.scholarar.roombooking.auth.AuthService;
import com.scholarar.roombooking.auth.JwtService;
import com.scholarar.roombooking.auth.LoginLimitProperties;
import com.scholarar.roombooking.auth.LoginLimiter;
import com.scholarar.roombooking.auth.JwtUserConverter;
import com.scholarar.roombooking.auth.SecurityConfig;
import com.scholarar.roombooking.auth.TestTokens;
import com.scholarar.roombooking.auth.dto.LoginRequest;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.common.web.PageResponse;
import com.scholarar.roombooking.user.dto.ChangePasswordRequest;
import com.scholarar.roombooking.user.dto.CreateUserRequest;
import com.scholarar.roombooking.user.dto.ResetPasswordRequest;
import com.scholarar.roombooking.user.dto.UpdateUserRequest;
import com.scholarar.roombooking.user.dto.UserResponse;

// Case numbers match the user admin test list (A42–A44).
@Import({UserService.class, AuthService.class, LoginLimiter.class, JwtService.class, SecurityConfig.class, UserServiceIT.FixedClock.class})
@EnableConfigurationProperties({AuthProperties.class, LoginLimitProperties.class, EmailProperties.class,
        FirstAdminProperties.class})
@TestPropertySource(properties = {
        "auth.jwt-secret=" + TestTokens.SECRET,
        "auth.token-lifetime=8h",
        "auth.email.allowed-domains=",
        "auth.first-admin.min-password-length=8"})
class UserServiceIT extends AbstractPostgresIT {

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-28T03:00:00Z"), ZoneId.of("Asia/Phnom_Penh"));
        }
    }

    @Autowired
    private UserService service;

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthService authService;

    private User admin;

    // BCrypt takes at most 72 bytes, and one Khmer letter is 3 bytes
    private static final String KHMER_72_BYTES = "ក".repeat(24);
    private static final String KHMER_90_BYTES = "ក".repeat(30);

    @BeforeEach
    void setUp() {
        admin = users.save(new User("Admin", "admin@example.com", "hash", Role.ADMIN));
    }

    @Nested
    @DisplayName("Create")
    class Create {

        @Test
        @DisplayName("3. Create a user: saved, never returns the password, can log in with it")
        void create() {
            UserResponse created = service.create(
                    new CreateUserRequest("Dara", "dara@example.com", "temp-pass-1", Role.MEMBER));

            assertThat(created.id()).isNotNull();
            assertThat(created.role()).isEqualTo(Role.MEMBER);
            assertThat(created.active()).isTrue();
            assertThat(created.toString()).doesNotContain("temp-pass-1");
            assertThat(authService.login(new LoginRequest("dara@example.com", "temp-pass-1")).token()).isNotBlank();
        }

        @Test
        @DisplayName("4. Email is saved in lowercase (A40)")
        void lowercaseEmail() {
            UserResponse created = service.create(
                    new CreateUserRequest("Dana", " Dana@X.com ", "temp-pass-1", Role.MEMBER));

            assertThat(created.email()).isEqualTo("dana@x.com");
        }

        @Test
        @DisplayName("5. Duplicate email in another letter case -> EMAIL_TAKEN")
        void duplicateEmail() {
            assertThatThrownBy(() -> service.create(
                    new CreateUserRequest("Other", "ADMIN@example.com", "temp-pass-1", Role.MEMBER)))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.EMAIL_TAKEN);
        }

        @Test
        @DisplayName("6. Password under 8 characters -> VALIDATION_FAILED (A42)")
        void shortPassword() {
            assertThatThrownBy(() -> service.create(
                    new CreateUserRequest("Dara", "dara@example.com", "short", Role.MEMBER)))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.VALIDATION_FAILED);
            assertThat(users.findByEmail("dara@example.com")).isEmpty();
        }

        @Test
        @DisplayName("17. Password over 72 bytes (30 Khmer letters) -> VALIDATION_FAILED, nobody created")
        void tooManyBytes() {
            assertThatThrownBy(() -> service.create(
                    new CreateUserRequest("Dara", "dara@example.com", KHMER_90_BYTES, Role.MEMBER)))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.VALIDATION_FAILED);
            assertThat(users.findByEmail("dara@example.com")).isEmpty();
        }

        @Test
        @DisplayName("18. Password of exactly 72 bytes (24 Khmer letters) -> saved, can log in")
        void exactlyMaxBytes() {
            service.create(new CreateUserRequest("Dara", "dara@example.com", KHMER_72_BYTES, Role.MEMBER));

            assertThat(authService.login(new LoginRequest("dara@example.com", KHMER_72_BYTES)).token()).isNotBlank();
        }
    }

    @Test
    @DisplayName("7. List with active=false gives only inactive users, in pages")
    void listInactive() {
        for (String name : new String[] {"Bora", "Chan", "Dara"}) {
            User u = new User(name, name.toLowerCase() + "@example.com", "hash", Role.MEMBER);
            u.setActive(false);
            users.save(u);
        }

        PageResponse<UserResponse> page = service.list(false, PageRequest.of(0, 2, Sort.by("fullName")));

        assertThat(page.content()).extracting(UserResponse::fullName).containsExactly("Bora", "Chan");
        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.totalPages()).isEqualTo(2);
    }

    @Nested
    @DisplayName("Edit")
    class Edit {

        @Test
        @DisplayName("8. Change name and role: the next request gets the new role (A41)")
        void changeNameAndRole() {
            User dara = member("dara@example.com");

            UserResponse updated = service.update(dara.getId(), new UpdateUserRequest("Dara Sok", Role.ADMIN, null));

            assertThat(updated.fullName()).isEqualTo("Dara Sok");
            assertThat(updated.role()).isEqualTo(Role.ADMIN);
            assertThat(converter().convert(jwtFor(dara)).getAuthorities())
                    .extracting(Object::toString).containsExactly("ROLE_ADMIN");
        }

        @Test
        @DisplayName("9. Deactivate a user: their old token is refused (USER_INACTIVE)")
        void deactivate() {
            User dara = member("dara@example.com");

            service.update(dara.getId(), new UpdateUserRequest(null, null, false));

            // SecurityErrorHandler turns DisabledException into 403 USER_INACTIVE
            assertThatThrownBy(() -> converter().convert(jwtFor(dara))).isInstanceOf(DisabledException.class);
        }

        @Test
        @DisplayName("10. Email never changes on edit (A44)")
        void emailUnchanged() {
            User dara = member("dara@example.com");

            UserResponse updated = service.update(dara.getId(), new UpdateUserRequest("Dara Sok", null, null));

            assertThat(updated.email()).isEqualTo("dara@example.com");
        }

        @Test
        @DisplayName("11. Unknown id -> NOT_FOUND")
        void unknownId() {
            assertThatThrownBy(() -> service.update(9999L, new UpdateUserRequest("X", null, null)))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.NOT_FOUND);
        }

        @Test
        @DisplayName("12. Remove ADMIN from the last active admin -> LAST_ADMIN (A43)")
        void demoteLastAdmin() {
            assertThatThrownBy(() -> service.update(admin.getId(), new UpdateUserRequest(null, Role.MEMBER, null)))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.LAST_ADMIN);
            assertThat(users.findById(admin.getId()).orElseThrow().getRole()).isEqualTo(Role.ADMIN);
        }

        @Test
        @DisplayName("13. Deactivate the last active admin -> LAST_ADMIN (A43)")
        void deactivateLastAdmin() {
            // An inactive admin doesn't count
            User oldAdmin = new User("Old", "old@example.com", "hash", Role.ADMIN);
            oldAdmin.setActive(false);
            users.save(oldAdmin);

            assertThatThrownBy(() -> service.update(admin.getId(), new UpdateUserRequest(null, null, false)))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.LAST_ADMIN);
            assertThat(users.findById(admin.getId()).orElseThrow().isActive()).isTrue();
        }

        @Test
        @DisplayName("14. With two active admins, an admin can demote or deactivate themselves")
        void twoAdmins() {
            users.save(new User("Second", "second@example.com", "hash", Role.ADMIN));

            UserResponse updated = service.update(admin.getId(), new UpdateUserRequest(null, Role.MEMBER, false));

            assertThat(updated.role()).isEqualTo(Role.MEMBER);
            assertThat(updated.active()).isFalse();
        }
    }

    @Nested
    @DisplayName("Reset password")
    class ResetPassword {

        @Test
        @DisplayName("15. After a reset the old password fails and the new one works")
        void reset() {
            User dara = users.save(new User("Dara", "dara@example.com",
                    passwordEncoder.encode("old-password"), Role.MEMBER));

            service.resetPassword(dara.getId(), new ResetPasswordRequest("new-password"));

            assertThatThrownBy(() -> authService.login(new LoginRequest("dara@example.com", "old-password")))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.INVALID_CREDENTIALS);
            assertThat(authService.login(new LoginRequest("dara@example.com", "new-password")).token()).isNotBlank();
        }

        @Test
        @DisplayName("16. New password under 8 characters -> VALIDATION_FAILED (A42)")
        void shortPassword() {
            User dara = member("dara@example.com");

            assertThatThrownBy(() -> service.resetPassword(dara.getId(), new ResetPasswordRequest("short")))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.VALIDATION_FAILED);
        }

        @Test
        @DisplayName("19. New password over 72 bytes -> VALIDATION_FAILED, the old one still works")
        void tooManyBytes() {
            User dara = users.save(new User("Dara", "dara@example.com",
                    passwordEncoder.encode("old-password"), Role.MEMBER));

            assertThatThrownBy(() -> service.resetPassword(dara.getId(), new ResetPasswordRequest(KHMER_90_BYTES)))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.VALIDATION_FAILED);
            assertThat(authService.login(new LoginRequest("dara@example.com", "old-password")).token()).isNotBlank();
        }
    }

    @Nested
    @DisplayName("Change my password (A60)")
    class ChangePassword {

        private User dara;

        @BeforeEach
        void setUp() {
            dara = users.save(new User("Dara", "dara@example.com",
                    passwordEncoder.encode("old-password"), Role.MEMBER));
        }

        @Test
        @DisplayName("P3. Current password is right -> the new one logs in, the old one fails")
        void changed() {
            service.changePassword(dara.getId(), new ChangePasswordRequest("old-password", "new-password"));

            assertThat(authService.login(new LoginRequest("dara@example.com", "new-password")).token()).isNotBlank();
            assertThatThrownBy(() -> authService.login(new LoginRequest("dara@example.com", "old-password")))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        }

        @Test
        @DisplayName("P4. Current password is wrong -> WRONG_PASSWORD, nothing changes")
        void wrongCurrentPassword() {
            assertRefused(new ChangePasswordRequest("not-my-password", "new-password"), ErrorCode.WRONG_PASSWORD);
        }

        @Test
        @DisplayName("P5. New password under 8 characters -> VALIDATION_FAILED, nothing changes")
        void shortNewPassword() {
            assertRefused(new ChangePasswordRequest("old-password", "short"), ErrorCode.VALIDATION_FAILED);
        }

        @Test
        @DisplayName("P7. New password over 72 bytes -> VALIDATION_FAILED, nothing changes")
        void tooManyBytes() {
            assertRefused(new ChangePasswordRequest("old-password", KHMER_90_BYTES), ErrorCode.VALIDATION_FAILED);
        }

        private void assertRefused(ChangePasswordRequest request, ErrorCode code) {
            assertThatThrownBy(() -> service.changePassword(dara.getId(), request))
                    .isInstanceOf(ApiException.class)
                    .extracting("code").isEqualTo(code);
            assertThat(authService.login(new LoginRequest("dara@example.com", "old-password")).token()).isNotBlank();
        }
    }

    private User member(String email) {
        return users.save(new User("Dara", email, "hash", Role.MEMBER));
    }

    private JwtUserConverter converter() {
        return new JwtUserConverter(users);
    }

    private static Jwt jwtFor(User user) {
        return Jwt.withTokenValue("token").header("alg", "HS256").subject(user.getId().toString()).build();
    }
}
