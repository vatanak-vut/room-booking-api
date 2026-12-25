package com.scholarar.roombooking.booking;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.scholarar.roombooking.booking.dto.DayScheduleResponse;

@RestController
@RequestMapping("/api/schedule")
public class ScheduleController {

    private final ScheduleService service;

    public ScheduleController(ScheduleService service) {
        this.service = service;
    }

    // No date -> today, worked out in the service with the Clock (A54)
    @GetMapping
    public DayScheduleResponse forDay(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate date) {
        return service.forDay(date);
    }
}
