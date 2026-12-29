package com.scholarar.roombooking.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;

// Blocks an email after too many wrong passwords (A71). In memory, so a restart clears it.
@Component
public class LoginLimiter {

    private record Tries(int count, Instant lastCounted) {
    }

    private final Map<String, Tries> triesByEmail = new ConcurrentHashMap<>();
    private final LoginLimitProperties properties;
    private final Clock clock;

    public LoginLimiter(LoginLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    // Call before checking the password; the email must already be normalized
    public void countTry(String email) {
        Instant now = clock.instant();
        // Made-up emails must not fill the memory
        triesByEmail.values().removeIf(tries -> isOver(tries, now));

        // compute() is atomic: two tries at once can't both become number 5
        Tries tries = triesByEmail.compute(email, (key, old) -> next(old, now));
        if (tries.count() > properties.maxAttempts()) {
            throw new ApiException(ErrorCode.TOO_MANY_ATTEMPTS, "Too many wrong tries. Wait "
                    + properties.blockTime().toMinutes() + " minutes, then try again.");
        }
    }

    // Call after a correct login
    public void clear(String email) {
        triesByEmail.remove(email);
    }

    private Tries next(Tries old, Instant now) {
        if (old == null || isOver(old, now)) {
            return new Tries(1, now);
        }
        // Already blocked: keep the old time, so trying again doesn't make the block longer
        Instant lastCounted = old.count() < properties.maxAttempts() ? now : old.lastCounted();
        return new Tries(Math.min(old.count(), properties.maxAttempts()) + 1, lastCounted);
    }

    private boolean isOver(Tries tries, Instant now) {
        return !now.isBefore(tries.lastCounted().plus(properties.blockTime()));
    }
}
