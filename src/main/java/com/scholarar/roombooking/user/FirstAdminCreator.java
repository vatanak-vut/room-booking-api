package com.scholarar.roombooking.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

// Creates the first admin on startup so someone can log in (A23)
@Component
public class FirstAdminCreator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstAdminCreator.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final FirstAdminProperties settings;
    private final EmailProperties emails;

    public FirstAdminCreator(UserRepository users, PasswordEncoder passwordEncoder, FirstAdminProperties settings,
                             EmailProperties emails) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.settings = settings;
        this.emails = emails;
    }

    @Override
    public void run(ApplicationArguments args) {
        createIfNeeded();
    }

    void createIfNeeded() {
        // First so a restart never adds a second admin or resets a password
        if (users.count() > 0) {
            return;
        }

        if (settings.email().isBlank() || settings.password().isBlank()) {
            log.warn("No users yet and APP_ADMIN_EMAIL / APP_ADMIN_PASSWORD not set: nobody can log in");
            return;
        }
        // This admin could never log in
        if (!emails.isAllowed(User.normalizeEmail(settings.email()))) {
            throw new IllegalStateException("APP_ADMIN_EMAIL must use a domain from APP_EMAIL_DOMAINS");
        }
        if (settings.password().length() < settings.minPasswordLength()) {
            throw new IllegalStateException(
                    "APP_ADMIN_PASSWORD must be at least " + settings.minPasswordLength() + " characters");
        }

        User admin = new User(settings.name(), settings.email(), passwordEncoder.encode(settings.password()), Role.ADMIN);
        users.save(admin);
        // Never log the password
        log.info("Created first admin {}", admin.getEmail());
    }
}
