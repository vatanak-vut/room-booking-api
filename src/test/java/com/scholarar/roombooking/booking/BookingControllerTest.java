package com.scholarar.roombooking.booking;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;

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
import com.scholarar.roombooking.booking.dto.BookingResponse;
import com.scholarar.roombooking.common.web.PageResponse;

// HTTP only: the service is a mock, so no database is needed.
@WebMvcTest(BookingController.class)
@WithAppSecurity
class BookingControllerTest {

    private static final BookingResponse BOOKING = new BookingResponse(42L,
            new BookingResponse.RoomSummary(3L, "Meeting Room A"),
            OffsetDateTime.parse("2026-12-28T09:00:00+07:00"),
            OffsetDateTime.parse("2026-12-28T10:30:00+07:00"),
            "Student consultation", 4, "Sokha (Counselling team)",
            new BookingResponse.UserSummary(7L, "Dara"),
            BookingStatus.APPROVED, 0L);

    // Logged in as user 7; the real token check is tested in SecurityConfigTest
    private static final RequestPostProcessor DARA = jwt()
            .jwt(token -> token.subject("7"))
            .authorities(new SimpleGrantedAuthority("ROLE_MEMBER"));

    private static final String VALID_BODY = """
            {"roomId": 3, "startAt": "2026-12-28T09:00:00+07:00", "endAt": "2026-12-28T10:30:00+07:00",
             "purpose": "Student consultation", "attendees": 4, "bookedFor": "Sokha (Counselling team)"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BookingService service;

    @Test
    @DisplayName("11. POST a valid booking -> 201, Location header and the api.md JSON shape")
    void createValid() throws Exception {
        when(service.create(any(), eq(7L))).thenReturn(BOOKING);

        mvc.perform(post("/api/bookings").with(DARA).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/bookings/42")))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.room.id").value(3))
                .andExpect(jsonPath("$.room.name").value("Meeting Room A"))
                .andExpect(jsonPath("$.startAt").value("2026-12-28T09:00:00+07:00"))
                .andExpect(jsonPath("$.endAt").value("2026-12-28T10:30:00+07:00"))
                .andExpect(jsonPath("$.bookedFor").value("Sokha (Counselling team)"))
                .andExpect(jsonPath("$.bookedBy.id").value(7))
                .andExpect(jsonPath("$.bookedBy.fullName").value("Dara"))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    @DisplayName("12. POST with no roomId, blank purpose, 0 attendees -> 400 VALIDATION_FAILED, service never called")
    void createInvalid() throws Exception {
        mvc.perform(post("/api/bookings").with(DARA).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startAt": "2026-12-28T09:00:00+07:00", "endAt": "2026-12-28T10:30:00+07:00",
                                 "purpose": " ", "attendees": 0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(3));

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("13. bookedBy comes from the token, not the body")
    void bookedByFromToken() throws Exception {
        when(service.create(any(), any())).thenReturn(BOOKING);
        String bodyWithFakeOwner = VALID_BODY.replace("\"roomId\": 3,", "\"roomId\": 3, \"bookedBy\": 99,");

        mvc.perform(post("/api/bookings").with(DARA).contentType(MediaType.APPLICATION_JSON)
                        .content(bodyWithFakeOwner))
                .andExpect(status().isCreated());

        verify(service).create(any(), eq(7L));
    }

    @Test
    @DisplayName("PUT and cancel pass the booking id and the token's user to the service")
    void editAndCancelUseToken() throws Exception {
        when(service.update(eq(42L), any(), eq(7L))).thenReturn(BOOKING);
        when(service.cancel(eq(42L), any(), eq(7L))).thenReturn(BOOKING);

        mvc.perform(put("/api/bookings/42").with(DARA).contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY.replace("}", ", \"version\": 0}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42));
        mvc.perform(post("/api/bookings/42/cancel").with(DARA).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\": 0}"))
                .andExpect(status().isOk());

        verify(service).update(eq(42L), any(), eq(7L));
        verify(service).cancel(eq(42L), any(), eq(7L));
    }

    @Test
    @DisplayName("26. PUT and cancel with no token -> 401 UNAUTHORIZED")
    void editAndCancelNeedToken() throws Exception {
        mvc.perform(put("/api/bookings/42").contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY.replace("}", ", \"version\": 0}")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(post("/api/bookings/42/cancel").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\": 0}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        verifyNoInteractions(service);
    }

    // ---------------------------------------------------------------- lists (A51-A53)

    @Test
    @DisplayName("GET list -> 200, PageResponse shape, times and filters reach the service")
    void listValid() throws Exception {
        when(service.list(any(), any(), eq(3L), eq(BookingStatus.CANCELLED), any()))
                .thenReturn(new PageResponse<>(List.of(BOOKING), 0, 20, 1, 1));

        mvc.perform(get("/api/bookings").with(DARA)
                        .param("from", "2026-12-28T08:00:00+07:00")
                        .param("to", "2026-12-29T08:00:00+07:00")
                        .param("roomId", "3")
                        .param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(42))
                .andExpect(jsonPath("$.totalElements").value(1));

        verify(service).list(eq(OffsetDateTime.parse("2026-12-28T08:00:00+07:00")),
                eq(OffsetDateTime.parse("2026-12-29T08:00:00+07:00")), eq(3L), eq(BookingStatus.CANCELLED), any());
    }

    @Test
    @DisplayName("L10. GET list with no 'from' or no 'to' -> 400 VALIDATION_FAILED, service never called")
    void listNeedsFromAndTo() throws Exception {
        mvc.perform(get("/api/bookings").with(DARA).param("to", "2026-12-29T08:00:00+07:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mvc.perform(get("/api/bookings").with(DARA).param("from", "2026-12-28T08:00:00+07:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("L11. GET list, mine and one booking with no token -> 401 UNAUTHORIZED")
    void readsNeedToken() throws Exception {
        mvc.perform(get("/api/bookings").param("from", "2026-12-28T08:00:00+07:00")
                        .param("to", "2026-12-29T08:00:00+07:00"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/bookings/mine")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/bookings/42")).andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("GET mine -> uses the token's user, upcoming=true by default")
    void mineUsesTokenAndDefault() throws Exception {
        when(service.mine(eq(7L), eq(true), any())).thenReturn(new PageResponse<>(List.of(BOOKING), 0, 20, 1, 1));

        mvc.perform(get("/api/bookings/mine").with(DARA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(42));

        verify(service).mine(eq(7L), eq(true), any());
    }

    @Test
    @DisplayName("GET one booking -> 200 with the booking")
    void getOne() throws Exception {
        when(service.get(42L)).thenReturn(BOOKING);

        mvc.perform(get("/api/bookings/42").with(DARA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42));
    }

    @Test
    @DisplayName("30. Cancel with a reason over 255 characters -> 400 VALIDATION_FAILED")
    void cancelReasonTooLong() throws Exception {
        String body = "{\"reason\": \"" + "x".repeat(256) + "\", \"version\": 0}";

        mvc.perform(post("/api/bookings/42/cancel").with(DARA).contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verifyNoInteractions(service);
    }
}
