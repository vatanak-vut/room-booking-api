package com.scholarar.roombooking.user;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import com.scholarar.roombooking.user.dto.RegisterRequest;

// HTTP only: the services are mocks. Case numbers match the registration test list (A78).
@WebMvcTest({RegistrationController.class, UserController.class})
@WithAppSecurity
class RegistrationControllerTest {

    private static final RequestPostProcessor ADMIN = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    private static final RequestPostProcessor MEMBER = jwt().authorities(new SimpleGrantedAuthority("ROLE_MEMBER"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegistrationService registration;

    @MockitoBean
    private UserService userService;

    @Test
    @DisplayName("2. Register without a login, with \"role\": \"ADMIN\" -> 202, the role never reaches the service")
    void roleIgnored() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": "Dara", "email": "dara@example.com", "password": "my-password",
                         "role": "ADMIN", "active": true}
                        """))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));

        verify(registration).register(new RegisterRequest("Dara", "dara@example.com", "my-password"));
    }

    @Test
    @DisplayName("4. Blank name, bad email or no password -> 400 VALIDATION_FAILED, service never called")
    void badFields() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"fullName": " ", "email": "not-an-email"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(registration);
    }

    @Test
    @DisplayName("13. Only an ADMIN can list or reject waiting users")
    void onlyAdmins() throws Exception {
        mvc.perform(get("/api/users/waiting").with(MEMBER)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/users/5").with(MEMBER)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/users/5")).andExpect(status().isUnauthorized());
        verifyNoInteractions(userService);

        mvc.perform(get("/api/users/waiting").with(ADMIN)).andExpect(status().isOk());
        mvc.perform(delete("/api/users/5").with(ADMIN)).andExpect(status().isNoContent());
        verify(userService).reject(5L);
    }
}
