package com.scholarar.roombooking.user;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.user.dto.RegisterRequest;

// People ask for an account; an admin approves it (A78)
@Service
public class RegistrationService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final EmailProperties emails;
    private final int minPasswordLength;
    private final int maxWaiting;

    public RegistrationService(UserRepository users, PasswordEncoder passwordEncoder, EmailProperties emails,
                               FirstAdminProperties passwordSettings, RegistrationProperties settings) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.emails = emails;
        this.minPasswordLength = passwordSettings.minPasswordLength();
        this.maxWaiting = settings.maxWaiting();
    }

    public void register(RegisterRequest request) {
        PasswordRules.check(request.password(), minPasswordLength);
        String email = User.normalizeEmail(request.email());
        emails.check(email);
        // Before the email check, so a full list gives everyone the same answer
        if (users.countByPendingTrue() >= maxWaiting) {
            throw new ApiException(ErrorCode.REGISTRATION_CLOSED,
                    "New accounts can't be requested right now. Ask an admin for help.");
        }
        // Hash even for a known email, so the response time doesn't reveal it
        String hash = passwordEncoder.encode(request.password());
        if (users.existsByEmail(email)) {
            return;
        }
        try {
            users.saveAndFlush(User.waiting(request.fullName().strip(), email, hash));
        } catch (DataIntegrityViolationException e) {
            // The same email was sent twice at once: the first one is saved
            if (!users.existsByEmail(email)) {
                throw e;
            }
        }
    }
}
