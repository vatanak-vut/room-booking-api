package com.scholarar.roombooking.user;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.scholarar.roombooking.user.dto.RegisterRequest;

import jakarta.validation.Valid;

// Open to everyone, set in SecurityConfig
@RestController
@RequestMapping("/api/auth/register")
public class RegistrationController {

    private final RegistrationService service;

    public RegistrationController(RegistrationService service) {
        this.service = service;
    }

    // 202 with no body: the answer must not say if the email already has an account
    @PostMapping
    public ResponseEntity<Void> register(@Valid @RequestBody RegisterRequest request) {
        service.register(request);
        return ResponseEntity.accepted().build();
    }
}
