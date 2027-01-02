package com.scholarar.roombooking.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.scholarar.roombooking.auth.dto.LoginResponse;
import com.scholarar.roombooking.common.web.PageResponse;
import com.scholarar.roombooking.room.RoomController;
import com.scholarar.roombooking.room.RoomService;
import com.scholarar.roombooking.room.dto.RoomResponse;
import com.scholarar.roombooking.user.Role;
import com.scholarar.roombooking.user.User;
import com.scholarar.roombooking.user.UserRepository;

// Case numbers match the 4.1b test list. Tokens are real; the user lookup is mocked.
@WebMvcTest({RoomController.class, AuthController.class})
@WithAppSecurity
class SecurityConfigTest {

    private static final long MEMBER_ID = 1L;
    private static final long ADMIN_ID = 2L;
    private static final RoomResponse ROOM_A = new RoomResponse(7L, "Room A", "Floor 1", 10, "Projector", true, 0L);
    private static final String ROOM_JSON = """
            {"name": "Room A", "location": "Floor 1", "capacity": 10, "equipment": "Projector"}
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository users;

    @MockitoBean
    private RoomService roomService;

    @MockitoBean
    private AuthService authService;

    @BeforeEach
    void setUp() {
        givenUser(MEMBER_ID, Role.MEMBER, true);
        givenUser(ADMIN_ID, Role.ADMIN, true);
        when(roomService.list(any(), any())).thenReturn(new PageResponse<>(List.of(ROOM_A), 0, 20, 1, 1));
        when(roomService.create(any())).thenReturn(ROOM_A);
    }

    @Test
    @DisplayName("9. No token -> 401 UNAUTHORIZED")
    void noToken() throws Exception {
        mvc.perform(get("/api/rooms"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("10. Garbage token -> 401 UNAUTHORIZED")
    void garbageToken() throws Exception {
        mvc.perform(withToken(get("/api/rooms"), "not-a-real-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("11. Expired token -> 401 UNAUTHORIZED")
    void expiredToken() throws Exception {
        mvc.perform(withToken(get("/api/rooms"), TestTokens.expired(MEMBER_ID, Role.MEMBER)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("12. Token signed with another secret -> 401 UNAUTHORIZED")
    void wrongSecret() throws Exception {
        String forged = TestTokens.signedWith("another-secret-that-is-also-32-characters-long", ADMIN_ID, Role.ADMIN);

        mvc.perform(withToken(get("/api/rooms"), forged))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("13. MEMBER reads rooms -> 200")
    void memberCanRead() throws Exception {
        mvc.perform(withToken(get("/api/rooms"), TestTokens.valid(MEMBER_ID, Role.MEMBER)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("14. MEMBER creates a room -> 403 FORBIDDEN")
    void memberCannotCreate() throws Exception {
        mvc.perform(withToken(postRoom(), TestTokens.valid(MEMBER_ID, Role.MEMBER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("15. ADMIN creates a room -> 201")
    void adminCanCreate() throws Exception {
        mvc.perform(withToken(postRoom(), TestTokens.valid(ADMIN_ID, Role.ADMIN)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("16. Valid token, user now inactive -> 403 USER_INACTIVE")
    void inactiveUser() throws Exception {
        givenUser(MEMBER_ID, Role.MEMBER, false);

        mvc.perform(withToken(get("/api/rooms"), TestTokens.valid(MEMBER_ID, Role.MEMBER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_INACTIVE"));
    }

    @Test
    @DisplayName("17. Valid token, user no longer exists -> 401 UNAUTHORIZED")
    void unknownUser() throws Exception {
        when(users.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(withToken(get("/api/rooms"), TestTokens.valid(99L, Role.MEMBER)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("18. Token says ADMIN, database now says MEMBER -> 403 FORBIDDEN (A41)")
    void roleFromDatabase() throws Exception {
        givenUser(ADMIN_ID, Role.MEMBER, true);

        mvc.perform(withToken(postRoom(), TestTokens.valid(ADMIN_ID, Role.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("19. Login works without a token")
    void loginIsOpen() throws Exception {
        when(authService.login(any())).thenReturn(
                new LoginResponse("abc.def.ghi", OffsetDateTime.parse("2026-12-22T17:00:00+07:00")));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "admin@example.com", "password": "correct-password"}
                                """))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @DisplayName("W1. The page's own files load without a token")
    @ValueSource(strings = {"/", "/index.html", "/privacy.html", "/css/app.css", "/js/app.js", "/img/icon.png"})
    void pageFilesAreOpen(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @DisplayName("W2. Every other URL without a token -> 401")
    @ValueSource(strings = {"/api/schedule", "/api/auth/me", "/application.yml", "/something-else"})
    void otherUrlsStayLocked(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    // Browsers ask this first, before a page on another site may send a booking
    @Test
    @DisplayName("C1. Another website asks to send a request -> no CORS permission (A21)")
    void otherSiteMayNotSend() throws Exception {
        mvc.perform(options("/api/rooms")
                        .header(HttpHeaders.ORIGIN, "https://other-site.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    @DisplayName("C2. Another website reads rooms with a real token -> no CORS permission (A21)")
    void otherSiteMayNotRead() throws Exception {
        mvc.perform(withToken(get("/api/rooms"), TestTokens.valid(MEMBER_ID, Role.MEMBER))
                        .header(HttpHeaders.ORIGIN, "https://other-site.example"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    private void givenUser(long id, Role role, boolean active) {
        User user = new User("User " + id, "user" + id + "@example.com", "hash", role);
        user.setActive(active);
        when(users.findById(id)).thenReturn(Optional.of(user));
    }

    private static MockHttpServletRequestBuilder postRoom() {
        return post("/api/rooms").contentType(MediaType.APPLICATION_JSON).content(ROOM_JSON);
    }

    private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }
}
