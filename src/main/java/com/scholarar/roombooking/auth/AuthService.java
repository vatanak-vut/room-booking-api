package com.scholarar.roombooking.auth;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.scholarar.roombooking.auth.dto.LoginRequest;
import com.scholarar.roombooking.auth.dto.LoginResponse;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.user.EmailProperties;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

@Service
public class AuthService {

    // One message for a wrong email or password, so nobody can find out which emails exist
    private static final String BAD_LOGIN = "Wrong email or password";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailProperties emails;
    private final LoginLimiter loginLimiter;
    private final Clock clock;
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService,
                       EmailProperties emails, LoginLimiter loginLimiter, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.emails = emails;
        this.loginLimiter = loginLimiter;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode("dummy-password-never-used");
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String email = User.normalizeEmail(request.email());
        // Before the count, so a mistyped domain doesn't use up a try (A72)
        emails.check(email);
        // Before the password check, so many guesses at once can't all get through (A71)
        loginLimiter.countTry(email);
        Optional<User> found = users.findByEmail(email);

        // Run BCrypt even for unknown emails, so the response time doesn't reveal which emails exist
        String hash = found.map(User::getPasswordHash).orElse(dummyHash);
        boolean passwordOk = passwordEncoder.matches(request.password(), hash);

        // Only with the right password, so nobody else learns that this email registered (A78)
        if (passwordOk && found.filter(User::isPending).isPresent()) {
            loginLimiter.clear(email);
            throw new ApiException(ErrorCode.ACCOUNT_PENDING, "An admin has not approved your account yet.");
        }
        User user = found
                .filter(u -> passwordOk && u.isActive())
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_CREDENTIALS, BAD_LOGIN));

        loginLimiter.clear(email);
        JwtService.IssuedToken issued = jwtService.issue(user.getId(), user.getRole());
        // Return the time in Phnom Penh, e.g. 17:00+07:00 (A26)
        return new LoginResponse(issued.token(), OffsetDateTime.ofInstant(issued.expiresAt(), clock.getZone()));
    }
}
