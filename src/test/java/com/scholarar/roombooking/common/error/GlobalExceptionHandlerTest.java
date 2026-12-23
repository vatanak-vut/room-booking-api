package com.scholarar.roombooking.common.error;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.scholarar.roombooking.auth.WithAppSecurity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

// A test-only controller throws each kind of error; we check the JSON the handler returns (A22).
@WebMvcTest(controllers = GlobalExceptionHandlerTest.ThrowingController.class)
@Import(GlobalExceptionHandlerTest.ThrowingController.class)
@WithAppSecurity
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("1. ApiException becomes a ProblemDetail with code, title, detail and status")
    void apiException() throws Exception {
        mvc.perform(get("/test/over-capacity").with(jwt()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("OVER_CAPACITY"))
                .andExpect(jsonPath("$.title").value("Over capacity"))
                .andExpect(jsonPath("$.detail").value("6 people don't fit in a room with 4 seats."));
    }

    @Test
    @DisplayName("2. HTTP status comes from the error code (404, 409)")
    void statusFromCode() throws Exception {
        mvc.perform(get("/test/not-found").with(jwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mvc.perform(get("/test/already-booked").with(jwt()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_ALREADY_BOOKED"));
    }

    @Test
    @DisplayName("3. Invalid body becomes VALIDATION_FAILED with every bad field listed")
    void validation() throws Exception {
        mvc.perform(post("/test/validate").with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": " ", "capacity": 0 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(containsInAnyOrder("name", "capacity")));
    }

    @Test
    @DisplayName("4. Optimistic lock failure becomes 409 CONCURRENT_UPDATE")
    void optimisticLock() throws Exception {
        mvc.perform(get("/test/optimistic-lock").with(jwt()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    @Test
    @DisplayName("5. Unknown URL becomes 404 NOT_FOUND in the same format")
    void unknownUrl() throws Exception {
        mvc.perform(get("/test/does-not-exist").with(jwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.title").value("Not found"));
    }

    record SampleRequest(@NotBlank String name, @Positive int capacity) {
    }

    @RestController
    static class ThrowingController {

        @GetMapping("/test/over-capacity")
        void overCapacity() {
            throw new ApiException(ErrorCode.OVER_CAPACITY, "6 people don't fit in a room with 4 seats.");
        }

        @GetMapping("/test/not-found")
        void notFound() {
            throw new ApiException(ErrorCode.NOT_FOUND, "Room 99 not found.");
        }

        @GetMapping("/test/already-booked")
        void alreadyBooked() {
            throw new ApiException(ErrorCode.ROOM_ALREADY_BOOKED, "Room A is booked 09:00-10:00.");
        }

        @PostMapping("/test/validate")
        void validate(@Valid @RequestBody SampleRequest request) {
        }

        @GetMapping("/test/optimistic-lock")
        void optimisticLock() {
            throw new ObjectOptimisticLockingFailureException(Object.class, 1L);
        }
    }
}
