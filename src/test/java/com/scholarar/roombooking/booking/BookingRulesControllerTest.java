package com.scholarar.roombooking.booking;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

import com.scholarar.roombooking.auth.WithAppSecurity;

// Uses the real values from application.yml.
@WebMvcTest(BookingRulesController.class)
@WithAppSecurity
class BookingRulesControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("R1. Logged in -> 200 with the limits from application.yml")
    void rules() throws Exception {
        mvc.perform(get("/api/booking-rules").with(jwt().jwt(token -> token.subject("7"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stepMinutes").value(15))
                .andExpect(jsonPath("$.maxMinutes").value(120))
                .andExpect(jsonPath("$.maxDaysAhead").value(30));
    }

    @Test
    @DisplayName("R3. The public holidays from application.yml, with date and name (A79)")
    void holidays() throws Exception {
        mvc.perform(get("/api/booking-rules").with(jwt().jwt(token -> token.subject("7"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holidays[?(@.date == '2027-01-07')].name").value("Victory over Genocide Day"));
    }

    @Test
    @DisplayName("R4. Open days, office hours, time zone and location for the Home page (A80)")
    void office() throws Exception {
        mvc.perform(get("/api/booking-rules").with(jwt().jwt(token -> token.subject("7"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openDays.length()").value(6))
                .andExpect(jsonPath("$.openDays[0]").value("MONDAY"))
                .andExpect(jsonPath("$.officeHours.open").value("08:00"))
                .andExpect(jsonPath("$.officeHours.close").value("17:00"))
                .andExpect(jsonPath("$.zone").value("Asia/Phnom_Penh"))
                .andExpect(jsonPath("$.location").value("Scholarar Office"));
    }

    @Test
    @DisplayName("R2. No token -> 401 UNAUTHORIZED")
    void needsToken() throws Exception {
        mvc.perform(get("/api/booking-rules"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
