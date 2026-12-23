package com.scholarar.roombooking.room;

import java.net.URI;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.scholarar.roombooking.common.web.PageResponse;
import com.scholarar.roombooking.room.dto.CreateRoomRequest;
import com.scholarar.roombooking.room.dto.RoomResponse;
import com.scholarar.roombooking.room.dto.UpdateRoomRequest;

import jakarta.validation.Valid;

// Admin endpoints (create, edit, activate, deactivate) stay open until Phase 4 login (A36).
@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService service;

    public RoomController(RoomService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<RoomResponse> list(@RequestParam(required = false) Boolean active,
                                           @PageableDefault(sort = "name") Pageable pageable) {
        return service.list(active, pageable);
    }

    @GetMapping("/{id}")
    public RoomResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<RoomResponse> create(@Valid @RequestBody CreateRoomRequest request) {
        RoomResponse room = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(room.id()).toUri();
        return ResponseEntity.created(location).body(room);
    }

    @PutMapping("/{id}")
    public RoomResponse update(@PathVariable Long id, @Valid @RequestBody UpdateRoomRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/deactivate")
    public RoomResponse deactivate(@PathVariable Long id) {
        return service.deactivate(id);
    }

    @PostMapping("/{id}/activate")
    public RoomResponse activate(@PathVariable Long id) {
        return service.activate(id);
    }
}
