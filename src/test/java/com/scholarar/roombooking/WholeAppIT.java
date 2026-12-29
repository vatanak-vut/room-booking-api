package com.scholarar.roombooking;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.scholarar.roombooking.auth.TestTokens;

// Starts the whole app. Empty settings: never use the real admin or bot from .env.
@SpringBootTest(properties = {
        "auth.jwt-secret=" + TestTokens.SECRET,
        "auth.first-admin.email=",
        "auth.first-admin.password=",
        "notification.telegram.bot-token=",
        "notification.telegram.chat-id="})
@AutoConfigureMockMvc
class WholeAppIT {

    // The same database as the other tests, so only one container starts
    @ServiceConnection
    static final PostgreSQLContainer postgres = AbstractPostgresIT.postgres;

    @Autowired
    private MockMvc mvc;

    @ParameterizedTest
    @DisplayName("A1. Sort by a field that doesn't exist -> 400 VALIDATION_FAILED")
    @ValueSource(strings = {"/api/rooms?sort=nope", "/api/users?sort=nope"})
    void unknownSort(String url) throws Exception {
        mvc.perform(get(url).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
