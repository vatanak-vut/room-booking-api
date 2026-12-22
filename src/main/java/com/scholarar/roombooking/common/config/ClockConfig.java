package com.scholarar.roombooking.common.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.scholarar.roombooking.booking.policy.BookingProperties;

/**
 * The one place that knows the real time (A27). Every class that needs "now" asks for a
 * Clock, so tests can replace it with Clock.fixed(...).
 */
@Configuration
public class ClockConfig {

    @Bean
    Clock clock(BookingProperties properties) {
        return Clock.system(properties.zone());
    }
}
