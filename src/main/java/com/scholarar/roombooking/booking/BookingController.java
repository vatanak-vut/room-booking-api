package com.scholarar.roombooking.booking;

import java.net.URI;
import java.time.OffsetDateTime;

import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.scholarar.roombooking.booking.dto.BookingResponse;
import com.scholarar.roombooking.booking.dto.CancelBookingRequest;
import com.scholarar.roombooking.booking.dto.CreateBookingRequest;
import com.scholarar.roombooking.booking.dto.UpdateBookingRequest;
import com.scholarar.roombooking.common.web.PageResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    // Clients must encode "+07:00" as %2B07:00, or "+" turns into a space
    @GetMapping
    public PageResponse<BookingResponse> list(@RequestParam @DateTimeFormat(iso = ISO.DATE_TIME) OffsetDateTime from,
                                              @RequestParam @DateTimeFormat(iso = ISO.DATE_TIME) OffsetDateTime to,
                                              @RequestParam(required = false) Long roomId,
                                              @RequestParam(required = false) BookingStatus status,
                                              Pageable pageable) {
        return service.list(from, to, roomId, status, pageable);
    }

    @GetMapping("/mine")
    public PageResponse<BookingResponse> mine(@RequestParam(defaultValue = "true") boolean upcoming,
                                              Pageable pageable, Authentication auth) {
        return service.mine(Long.valueOf(auth.getName()), upcoming, pageable);
    }

    @GetMapping("/{id}")
    public BookingResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    // The booker is whoever the token belongs to, never a field in the body
    @PostMapping
    public ResponseEntity<BookingResponse> create(@Valid @RequestBody CreateBookingRequest request,
                                                  Authentication auth) {
        BookingResponse booking = service.create(request, Long.valueOf(auth.getName()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(booking.id()).toUri();
        return ResponseEntity.created(location).body(booking);
    }

    // Who may edit is checked in BookingAccess, not here (A5)
    @PutMapping("/{id}")
    public BookingResponse update(@PathVariable Long id, @Valid @RequestBody UpdateBookingRequest request,
                                  Authentication auth) {
        return service.update(id, request, Long.valueOf(auth.getName()));
    }

    @PostMapping("/{id}/cancel")
    public BookingResponse cancel(@PathVariable Long id, @Valid @RequestBody CancelBookingRequest request,
                                  Authentication auth) {
        return service.cancel(id, request, Long.valueOf(auth.getName()));
    }
}
