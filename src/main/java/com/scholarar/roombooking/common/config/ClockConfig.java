package com.scholarar.roombooking.common.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.scholarar.roombooking.booking.policy.BookingProperties;

// Inject this instead of calling now(), so tests can fix the time (A27).
@Configuration
public class ClockConfig {

    @Bean
    Clock clock(BookingProperties properties) {
        return Clock.system(properties.zone());
    }
}
