package com.scholarar.roombooking.booking;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.scholarar.roombooking.booking.dto.BookingRulesResponse;
import com.scholarar.roombooking.booking.policy.BookingProperties;

// So the web page never copies these limits; BookingPolicy still checks every booking
@RestController
@RequestMapping("/api/booking-rules")
public class BookingRulesController {

    private final BookingProperties properties;
    private final String location;

    public BookingRulesController(BookingProperties properties, @Value("${booking.location}") String location) {
        this.properties = properties;
        this.location = location;
    }

    @GetMapping
    public BookingRulesResponse rules() {
        return BookingRulesResponse.from(properties, location);
    }
}
