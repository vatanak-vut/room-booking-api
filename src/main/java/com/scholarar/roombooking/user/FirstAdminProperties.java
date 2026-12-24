package com.scholarar.roombooking.user;

import org.springframework.boot.context.properties.ConfigurationProperties;

// auth.first-admin.* in application.yml; values come from .env (A23)
@ConfigurationProperties(prefix = "auth.first-admin")
public record FirstAdminProperties(String email, String password, String name, int minPasswordLength) {

    public FirstAdminProperties {
        email = email == null ? "" : email;
        password = password == null ? "" : password;
        name = name == null || name.isBlank() ? "Admin" : name.trim();
    }
}
