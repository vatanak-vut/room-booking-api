package com.scholarar.roombooking.common.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.scholarar.roombooking.auth.AuthService;
import com.scholarar.roombooking.auth.WithAppSecurity;
import com.scholarar.roombooking.booking.BookingService;
import com.scholarar.roombooking.booking.ScheduleService;
import com.scholarar.roombooking.room.RoomService;
import com.scholarar.roombooking.user.RegistrationService;
import com.scholarar.roombooking.user.UserService;

@WebMvcTest(properties = "APP_SWAGGER_ENABLED=true")
@WithAppSecurity
@WithSwagger
@MockitoBean(types = {AuthService.class, BookingService.class, ScheduleService.class, RoomService.class,
        UserService.class, RegistrationService.class})
class SwaggerOnTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("S4. On -> the page opens without a token")
    void pageIsOpen() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("S5. On -> the description lists the real endpoints")
    void listsEndpoints() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/bookings'].post").exists())
                .andExpect(jsonPath("$.paths['/api/rooms'].post").exists())
                .andExpect(jsonPath("$.paths['/api/auth/login'].post").exists());
    }

    @Test
    @DisplayName("S6. On -> \"Authorize\" takes the login token")
    void hasAuthorizeButton() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(jsonPath("$.components.securitySchemes.token.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.token.scheme").value("bearer"))
                .andExpect(jsonPath("$.security[0].token").exists());
    }

    @ParameterizedTest
    @DisplayName("S7. On -> the API itself still needs a token")
    @ValueSource(strings = {"/api/rooms", "/api/users", "/api/schedule"})
    void apiStaysLocked(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("S8. On -> a member still can't add a room")
    void memberCannotAddRoom() throws Exception {
        mvc.perform(post("/api/rooms").with(jwt()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name": "Room A", "capacity": 4}
                        """))
                .andExpect(status().isForbidden());
    }
}
