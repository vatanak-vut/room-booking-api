package com.scholarar.roombooking.room;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.scholarar.roombooking.auth.WithAppSecurity;
import com.scholarar.roombooking.common.error.ApiException;
import com.scholarar.roombooking.common.error.ErrorCode;
import com.scholarar.roombooking.common.web.PageResponse;
import com.scholarar.roombooking.room.dto.RoomResponse;

// HTTP only: the service is a mock, so no database is needed.
@WebMvcTest(RoomController.class)
@WithAppSecurity
class RoomControllerTest {

    private static final RoomResponse ROOM_A = new RoomResponse(7L, "Room A", "Floor 1", 10, "Projector", true, 0L);

    // Logged-in users; the real token check is tested in SecurityConfigTest
    private static final RequestPostProcessor ADMIN = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    private static final RequestPostProcessor MEMBER = jwt().authorities(new SimpleGrantedAuthority("ROLE_MEMBER"));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RoomService service;

    @Test
    @DisplayName("15. POST a valid room -> 201, Location header and the room as JSON")
    void createValid() throws Exception {
        when(service.create(any())).thenReturn(ROOM_A);

        mvc.perform(post("/api/rooms").with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Room A", "location": "Floor 1", "capacity": 10, "equipment": "Projector"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/rooms/7")))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.name").value("Room A"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    @DisplayName("16. POST an invalid room -> 400 VALIDATION_FAILED, service never called")
    void createInvalid() throws Exception {
        mvc.perform(post("/api/rooms").with(ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "", "capacity": 0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("17. GET list -> paged JSON, and size=500 is capped at 100 (A26)")
    void listCapped() throws Exception {
        when(service.list(isNull(), any())).thenReturn(new PageResponse<>(List.of(ROOM_A), 0, 100, 1, 1));

        mvc.perform(get("/api/rooms").with(MEMBER).param("size", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Room A"))
                .andExpect(jsonPath("$.totalElements").value(1));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).list(isNull(), pageable.capture());
        org.assertj.core.api.Assertions.assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    @DisplayName("25. GET available on a Sunday -> 400 with code OUTSIDE_OFFICE_HOURS (A37)")
    void availableSunday() throws Exception {
        when(service.findAvailable(any(), any(), anyInt()))
                .thenThrow(new ApiException(ErrorCode.OUTSIDE_OFFICE_HOURS, "Closed on Sunday."));

        mvc.perform(get("/api/rooms/available").with(MEMBER)
                        .param("start", "2026-12-27T10:00:00+07:00")
                        .param("end", "2026-12-27T11:00:00+07:00")
                        .param("attendees", "5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OUTSIDE_OFFICE_HOURS"));
    }

    @Test
    @DisplayName("25b. GET available with the times as ISO with offset -> list of rooms")
    void availableOk() throws Exception {
        when(service.findAvailable(any(), any(), anyInt())).thenReturn(List.of(ROOM_A));

        mvc.perform(get("/api/rooms/available").with(MEMBER)
                        .param("start", "2026-12-28T10:00:00+07:00")
                        .param("end", "2026-12-28T11:00:00+07:00")
                        .param("attendees", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Room A"));
    }

    @Test
    @DisplayName("25c. GET available with attendees=0 -> 400 VALIDATION_FAILED, service never called")
    void availableZeroAttendees() throws Exception {
        mvc.perform(get("/api/rooms/available").with(MEMBER)
                        .param("start", "2026-12-28T10:00:00+07:00")
                        .param("end", "2026-12-28T11:00:00+07:00")
                        .param("attendees", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verifyNoInteractions(service);
    }
}
