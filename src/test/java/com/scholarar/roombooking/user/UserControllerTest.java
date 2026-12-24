package com.scholarar.roombooking.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.scholarar.roombooking.auth.WithAppSecurity;
import com.scholarar.roombooking.user.dto.UpdateUserRequest;
import com.scholarar.roombooking.user.dto.UserResponse;

// HTTP only: the service is a mock. Case numbers match the user admin test list.
@WebMvcTest(UserController.class)
@WithAppSecurity
class UserControllerTest {

    private static final RequestPostProcessor ADMIN = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    private static final RequestPostProcessor MEMBER = jwt().authorities(new SimpleGrantedAuthority("ROLE_MEMBER"));

    private static final String NEW_USER_JSON = """
            {"fullName": "Dara", "email": "dara@example.com", "password": "temp-pass-1", "role": "MEMBER"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService service;

    @Test
    @DisplayName("1. MEMBER calls the user endpoints -> 403 FORBIDDEN")
    void memberForbidden() throws Exception {
        mvc.perform(get("/api/users").with(MEMBER))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(post("/api/users").with(MEMBER).contentType(MediaType.APPLICATION_JSON).content(NEW_USER_JSON))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/users/5").with(MEMBER).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/users/5/reset-password").with(MEMBER)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\": \"new-password\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("2. No token -> 401 UNAUTHORIZED")
    void noToken() throws Exception {
        mvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("3. ADMIN creates a user -> 201, no password in the response")
    void adminCreates() throws Exception {
        when(service.create(any())).thenReturn(new UserResponse(5L, "Dara", "dara@example.com", Role.MEMBER, true));

        mvc.perform(post("/api/users").with(ADMIN).contentType(MediaType.APPLICATION_JSON).content(NEW_USER_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    @DisplayName("10. PATCH with an email in the body: email is ignored, only name/role/active reach the service")
    void emailIgnored() throws Exception {
        when(service.update(eq(5L), any()))
                .thenReturn(new UserResponse(5L, "Dara Sok", "dara@example.com", Role.MEMBER, true));

        mvc.perform(patch("/api/users/5").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Dara Sok\", \"email\": \"new@example.com\"}"))
                .andExpect(status().isOk());

        verify(service).update(5L, new UpdateUserRequest("Dara Sok", null, null));
    }
}
