package com.scholarar.roombooking.user;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.scholarar.roombooking.auth.TestTokens;
import com.scholarar.roombooking.auth.WithAppSecurity;
import com.scholarar.roombooking.user.dto.ChangePasswordRequest;
import com.scholarar.roombooking.user.dto.UserResponse;

// Tokens are real, so these also check whose account is used.
@WebMvcTest(MeController.class)
@WithAppSecurity
class MeControllerTest {

    private static final long MY_ID = 5L;
    private static final String TOKEN = "Bearer " + TestTokens.valid(MY_ID, Role.MEMBER);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository users;

    @MockitoBean
    private UserService service;

    @BeforeEach
    void setUp() {
        when(users.findById(MY_ID))
                .thenReturn(Optional.of(new User("Dara", "dara@example.com", "hash", Role.MEMBER)));
    }

    @Test
    @DisplayName("P1. My profile -> 200 with id, name, email and role, never the password hash")
    void myProfile() throws Exception {
        when(service.me(MY_ID)).thenReturn(new UserResponse(MY_ID, "Dara", "dara@example.com", Role.MEMBER, true));

        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.fullName").value("Dara"))
                .andExpect(jsonPath("$.email").value("dara@example.com"))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    @DisplayName("P2. No token -> 401 UNAUTHORIZED")
    void noToken() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(put("/api/auth/me/password").contentType(MediaType.APPLICATION_JSON).content("""
                        {"currentPassword": "old-password", "newPassword": "new-password"}
                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("P3. Change password -> 204, for the token's own user")
    void changePassword() throws Exception {
        mvc.perform(put("/api/auth/me/password").header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"currentPassword": "old-password", "newPassword": "new-password"}
                                """))
                .andExpect(status().isNoContent());

        verify(service).changePassword(MY_ID, new ChangePasswordRequest("old-password", "new-password"));
    }

    @ParameterizedTest
    @DisplayName("P6. A field is empty -> 400 VALIDATION_FAILED")
    @ValueSource(strings = {
            "{\"currentPassword\": \"\", \"newPassword\": \"new-password\"}",
            "{\"currentPassword\": \"old-password\", \"newPassword\": \" \"}"})
    void emptyField(String json) throws Exception {
        mvc.perform(put("/api/auth/me/password").header(HttpHeaders.AUTHORIZATION, TOKEN)
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verifyNoInteractions(service);
    }
}
