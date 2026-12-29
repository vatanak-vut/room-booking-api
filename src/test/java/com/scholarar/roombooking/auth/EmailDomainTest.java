package com.scholarar.roombooking.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.scholarar.roombooking.auth.dto.LoginRequest;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.user.EmailProperties;
import com.scholarar.roombooking.user.FirstAdminProperties;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;
import com.scholarar.roombooking.user.UserService;
import com.scholarar.roombooking.user.dto.CreateUserRequest;

// Allowed email domains (A72). D8 is in FirstAdminCreatorIT.
class EmailDomainTest {

    private static final Instant NOW = Instant.parse("2026-12-28T03:00:00Z");
    private static final EmailProperties TWO_DOMAINS = new EmailProperties(List.of("gmail.com", "company.example"));
    private static final EmailProperties ANY_DOMAIN = new EmailProperties(List.of());

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final JwtService jwtService = mock(JwtService.class);

    @BeforeEach
    void setUp() {
        // Every account exists, so only the domain can stop a login
        when(users.findByEmail(anyString())).thenAnswer(call -> {
            User user = new User("Dara", call.getArgument(0), "hash", Role.MEMBER);
            ReflectionTestUtils.setField(user, "id", 1L);
            return Optional.of(user);
        });
        when(passwordEncoder.matches("right", "hash")).thenReturn(true);
        when(jwtService.issue(anyLong(), any())).thenReturn(new JwtService.IssuedToken("token", NOW));
    }

    @ParameterizedTest
    @DisplayName("D1, D4. An email from either domain, in any letter case -> logged in")
    @ValueSource(strings = {"dara@gmail.com", "admin@company.example", " Dara@GMAIL.com "})
    void allowedDomains(String email) {
        assertThat(login(TWO_DOMAINS, email)).isEqualTo("token");
    }

    @Test
    @DisplayName("D2. Another domain -> EMAIL_DOMAIN_NOT_ALLOWED, with an example")
    void otherDomain() {
        assertRefused(() -> login(TWO_DOMAINS, "dara@email.com"));
        assertThatThrownBy(() -> login(TWO_DOMAINS, "dara@email.com"))
                .hasMessage("Check your email address. It should look like example@gmail.com.");
    }

    @Test
    @DisplayName("D3. Many tries with a mistyped domain -> same error, never blocked")
    void mistypedDomainIsNotCounted() {
        AuthService authService = authService(TWO_DOMAINS);

        for (int i = 0; i < 7; i++) {
            assertRefused(() -> authService.login(new LoginRequest("dara@email.com", "right")));
        }
        verify(passwordEncoder, never()).matches(anyString(), any());
    }

    @ParameterizedTest
    @DisplayName("D5. A domain that only looks like an allowed one -> refused")
    @ValueSource(strings = {"dara@notgmail.com", "dara@gmail.com.evil.com", "dara@mail.gmail.com", "gmail.com"})
    void lookalikeDomains(String email) {
        assertRefused(() -> login(TWO_DOMAINS, email));
    }

    @Test
    @DisplayName("D6. Admin creates a user with another domain -> refused, nobody created")
    void createUser() {
        UserService userService = new UserService(users, passwordEncoder,
                new FirstAdminProperties("", "", "", 8), TWO_DOMAINS);

        assertRefused(() -> userService.create(
                new CreateUserRequest("Dara", "dara@email.com", "long-enough", Role.MEMBER)));
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("D7. The list is empty -> any domain is allowed")
    void emptyList() {
        assertThat(login(ANY_DOMAIN, "dara@email.com")).isEqualTo("token");
        assertThat(login(new EmailProperties(null), "dara@email.com")).isEqualTo("token");
    }

    private String login(EmailProperties emails, String email) {
        return authService(emails).login(new LoginRequest(email, "right")).token();
    }

    private AuthService authService(EmailProperties emails) {
        Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Phnom_Penh"));
        LoginLimiter limiter = new LoginLimiter(new LoginLimitProperties(5, Duration.ofMinutes(15)), clock);
        return new AuthService(users, passwordEncoder, jwtService, emails, limiter, clock);
    }

    private static void assertRefused(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOf(ApiException.class)
                .extracting("code").isEqualTo(ErrorCode.EMAIL_DOMAIN_NOT_ALLOWED);
    }
}
