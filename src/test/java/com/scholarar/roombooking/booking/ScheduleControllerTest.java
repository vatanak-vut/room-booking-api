package com.scholarar.roombooking.booking;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.scholarar.roombooking.auth.WithAppSecurity;

// HTTP only: the service is a mock, so no database is needed.
@WebMvcTest(ScheduleController.class)
@WithAppSecurity
class ScheduleControllerTest {

    private static final RequestPostProcessor DARA = jwt()
            .jwt(token -> token.subject("7"))
            .authorities(new SimpleGrantedAuthority("ROLE_MEMBER"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ScheduleService service;

    @Test
    @DisplayName("S10. Bad date -> 400 VALIDATION_FAILED, service never called")
    void badDate() throws Exception {
        mvc.perform(get("/api/schedule").with(DARA).param("date", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("S11. No token -> 401 UNAUTHORIZED")
    void needsToken() throws Exception {
        mvc.perform(get("/api/schedule"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
