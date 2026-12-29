package com.scholarar.roombooking.user;

import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;

// auth.email.* in application.yml; the list comes from .env (A72). Empty means any domain is allowed.
@ConfigurationProperties(prefix = "auth.email")
public record EmailProperties(List<String> allowedDomains) {

    public EmailProperties {
        allowedDomains = allowedDomains == null ? List.of()
                : allowedDomains.stream().map(domain -> domain.strip().toLowerCase(Locale.ROOT)).toList();
    }

    // Pass an email already normalized with User.normalizeEmail
    public boolean isAllowed(String email) {
        int at = email.lastIndexOf('@');
        return allowedDomains.isEmpty() || at > 0 && allowedDomains.contains(email.substring(at + 1));
    }

    public void check(String email) {
        if (!isAllowed(email)) {
            throw new ApiException(ErrorCode.EMAIL_DOMAIN_NOT_ALLOWED,
                    "Check your email address. It should look like example@" + allowedDomains.getFirst() + ".");
        }
    }
}
