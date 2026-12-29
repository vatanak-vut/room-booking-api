package com.scholarar.roombooking.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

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
import com.scholarar.roombooking.auth.AuthProperties;
import com.scholarar.roombooking.auth.AuthService;
import com.scholarar.roombooking.auth.JwtService;
import com.scholarar.roombooking.auth.LoginLimitProperties;
import com.scholarar.roombooking.auth.LoginLimiter;
import com.scholarar.roombooking.auth.SecurityConfig;
import com.scholarar.roombooking.auth.dto.LoginRequest;

// First admin from settings (A23). Each test builds the creator with its own settings.
@Import({AuthService.class, LoginLimiter.class, JwtService.class, SecurityConfig.class, FirstAdminCreatorIT.FixedClock.class})
@EnableConfigurationProperties({AuthProperties.class, LoginLimitProperties.class, EmailProperties.class})
// No domain list: a developer's own .env can't change these tests
@TestPropertySource(properties = {
        "auth.jwt-secret=test-secret-that-is-at-least-32-characters-long",
        "auth.email.allowed-domains="})
class FirstAdminCreatorIT extends AbstractPostgresIT {

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-22T02:00:00Z"), ZoneId.of("Asia/Phnom_Penh"));
        }
    }

    @Autowired
    private UserRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuthService authService;

    @Test
    @DisplayName("1. Empty table: one ADMIN, email lowercased, password stored as a BCrypt hash")
    void createsAdmin() {
        creator(" Admin@Example.COM ", "long-enough-password", "").createIfNeeded();

        assertThat(users.count()).isEqualTo(1);
        User admin = users.findAll().getFirst();
        assertThat(admin.getEmail()).isEqualTo("admin@example.com");
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.isActive()).isTrue();
        assertThat(admin.getFullName()).isEqualTo("Admin");
        assertThat(admin.getPasswordHash()).isNotEqualTo("long-enough-password");
        assertThat(passwordEncoder.matches("long-enough-password", admin.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("1b. APP_ADMIN_NAME is used when set")
    void usesNameFromSettings() {
        creator("admin@example.com", "long-enough-password", "Vatanak").createIfNeeded();

        assertThat(users.findAll().getFirst().getFullName()).isEqualTo("Vatanak");
    }

    @Test
    @DisplayName("2. The new admin can log in")
    void newAdminCanLogIn() {
        creator("admin@example.com", "long-enough-password", "").createIfNeeded();

        var response = authService.login(new LoginRequest("admin@example.com", "long-enough-password"));

        assertThat(response.token()).isNotBlank();
    }

    @Test
    @DisplayName("3. Table already has a user: nobody new, existing user unchanged")
    void doesNothingWhenUsersExist() {
        User existing = users.save(new User("Sok", "sok@example.com", "old-hash", Role.MEMBER));

        creator("admin@example.com", "long-enough-password", "").createIfNeeded();

        assertThat(users.count()).isEqualTo(1);
        User after = users.findById(existing.getId()).orElseThrow();
        assertThat(after.getPasswordHash()).isEqualTo("old-hash");
        assertThat(after.getRole()).isEqualTo(Role.MEMBER);
    }

    @Test
    @DisplayName("4. Email or password missing: nobody created, no error")
    void missingSettingsCreateNobody() {
        creator("", "long-enough-password", "").createIfNeeded();
        creator("admin@example.com", "  ", "").createIfNeeded();

        assertThat(users.count()).isZero();
    }

    @Test
    @DisplayName("5. Password shorter than 8 characters: startup fails, nobody created")
    void shortPasswordStopsStartup() {
        FirstAdminCreator creator = creator("admin@example.com", "1234567", "");

        assertThatThrownBy(creator::createIfNeeded)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_ADMIN_PASSWORD")
                .hasMessageContaining("8");
        assertThat(users.count()).isZero();
    }

    @Test
    @DisplayName("D8. Email domain not on the list: startup fails, nobody created (A72)")
    void domainNotAllowedStopsStartup() {
        var settings = new FirstAdminProperties("admin@example.com", "long-enough-password", "", 8);
        var creator = new FirstAdminCreator(users, passwordEncoder, settings, new EmailProperties(List.of("gmail.com")));

        assertThatThrownBy(creator::createIfNeeded)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_ADMIN_EMAIL")
                .hasMessageContaining("APP_EMAIL_DOMAINS");
        assertThat(users.count()).isZero();
    }

    private FirstAdminCreator creator(String email, String password, String name) {
        return new FirstAdminCreator(users, passwordEncoder, new FirstAdminProperties(email, password, name, 8),
                new EmailProperties(null));
    }
}
