package com.scholarar.roombooking.user;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.scholarar.roombooking.user.dto.ChangePasswordRequest;
import com.scholarar.roombooking.user.dto.UserResponse;

import jakarta.validation.Valid;

// The user id always comes from the token, so nobody can read or change another account
@RestController
@RequestMapping("/api/auth/me")
public class MeController {

    private final UserService service;

    public MeController(UserService service) {
        this.service = service;
    }

    @GetMapping
    public UserResponse me(Authentication auth) {
        return service.me(Long.valueOf(auth.getName()));
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                               Authentication auth) {
        service.changePassword(Long.valueOf(auth.getName()), request);
        return ResponseEntity.noContent().build();
    }
}
