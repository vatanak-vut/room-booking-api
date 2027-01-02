package com.scholarar.roombooking.booking.policy;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

// A public holiday; rooms are closed all day (A79)
public record Holiday(@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date, String name) {
}
