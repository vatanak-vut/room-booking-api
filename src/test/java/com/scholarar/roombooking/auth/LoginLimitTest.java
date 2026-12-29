package com.scholarar.roombooking.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.scholarar.roombooking.auth.dto.LoginRequest;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.user.EmailProperties;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// Limit on wrong logins (A71): 5 tries, then 15 minutes blocked.
class LoginLimitTest {

    private static final Instant START = Instant.parse("2026-12-28T03:00:00Z");
    private static final String DARA = "dara@x.com";
    private static final String SOKHA = "sokha@x.com";

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final Clock clock = mock(Clock.class);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Phnom_Penh"));
        timeIs(START);
        givenUser(1L, DARA);
        givenUser(2L, SOKHA);
        when(passwordEncoder.matches("right", "hash")).thenReturn(true);
        when(jwtService.issue(anyLong(), any())).thenReturn(new JwtService.IssuedToken("token", START));
        LoginLimiter limiter = new LoginLimiter(new LoginLimitProperties(5, Duration.ofMinutes(15)), clock);
        authService = new AuthService(users, passwordEncoder, jwtService, new EmailProperties(null), limiter, clock);
    }

    @Test
    @DisplayName("T1. 4 wrong tries, then the right password -> logged in")
    void fourWrongTries() {
        wrongTries(DARA, 4);

        assertLoggedIn(DARA);
    }

    @Test
    @DisplayName("T2. 5 wrong tries, then the right password -> TOO_MANY_ATTEMPTS")
    void fiveWrongTries() {
        wrongTries(DARA, 5);

        ApiException error = loginFails(DARA, "right");
        assertThat(error.getCode()).isEqualTo(ErrorCode.TOO_MANY_ATTEMPTS);
        assertThat(error).hasMessage("Too many wrong tries. Wait 15 minutes, then try again.");
    }

    @Test
    @DisplayName("T3. 14 min 59 s after the fifth try -> still blocked")
    void stillBlocked() {
        wrongTries(DARA, 5);

        timeIs(START.plus(Duration.ofMinutes(15)).minusSeconds(1));
        assertBlocked(DARA);
    }

    @Test
    @DisplayName("T4. Exactly 15 minutes later -> can log in, even after a try during the block")
    void blockEnds() {
        wrongTries(DARA, 5);
        timeIs(START.plus(Duration.ofMinutes(10)));
        assertBlocked(DARA);

        timeIs(START.plus(Duration.ofMinutes(15)));
        assertLoggedIn(DARA);
    }

    @Test
    @DisplayName("T5. A correct login starts the count again")
    void correctLoginClearsTheCount() {
        wrongTries(DARA, 4);
        assertLoggedIn(DARA);
        wrongTries(DARA, 4);

        assertLoggedIn(DARA);
    }

    @Test
    @DisplayName("T6. The same email in other letter case -> counted together (A40)")
    void letterCaseIgnored() {
        wrongTries("Dara@X.com", 3);
        wrongTries(DARA, 2);

        assertBlocked("DARA@x.com");
    }

    @Test
    @DisplayName("T7. One email is blocked -> other emails still work")
    void otherEmailsStillWork() {
        wrongTries(DARA, 5);

        assertBlocked(DARA);
        assertLoggedIn(SOKHA);
    }

    @Test
    @DisplayName("T8. An email that doesn't exist -> blocked the same way")
    void unknownEmail() {
        wrongTries("nobody@x.com", 5);

        assertBlocked("nobody@x.com");
    }

    @Test
    @DisplayName("T9. 20 wrong tries at the same moment -> only 5 reach the password check")
    void manyTriesAtOnce() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ErrorCode>> answers = new ArrayList<>();
        try (var threads = Executors.newFixedThreadPool(20)) {
            for (int i = 0; i < 20; i++) {
                answers.add(threads.submit(() -> {
                    start.await();
                    return loginFails(DARA, "wrong").getCode();
                }));
            }
            start.countDown();
        }

        List<ErrorCode> codes = new ArrayList<>();
        for (Future<ErrorCode> answer : answers) {
            codes.add(answer.get());
        }
        assertThat(codes).filteredOn(code -> code == ErrorCode.TOO_MANY_ATTEMPTS).hasSize(15);
        verify(passwordEncoder, times(5)).matches(anyString(), any());
    }

    private void givenUser(long id, String email) {
        User user = new User("User " + id, email, "hash", Role.MEMBER);
        ReflectionTestUtils.setField(user, "id", id);
        when(users.findByEmail(email)).thenReturn(Optional.of(user));
    }

    private void timeIs(Instant now) {
        when(clock.instant()).thenReturn(now);
    }

    private void wrongTries(String email, int count) {
        for (int i = 0; i < count; i++) {
            assertThat(loginFails(email, "wrong").getCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS);
        }
    }

    private void assertLoggedIn(String email) {
        assertThat(authService.login(new LoginRequest(email, "right")).token()).isEqualTo("token");
    }

    private void assertBlocked(String email) {
        assertThat(loginFails(email, "right").getCode()).isEqualTo(ErrorCode.TOO_MANY_ATTEMPTS);
    }

    private ApiException loginFails(String email, String password) {
        ApiException error = catchThrowableOfType(ApiException.class,
                () -> authService.login(new LoginRequest(email, password)));
        assertThat(error).as("login should fail").isNotNull();
        return error;
    }
}
