package gr.uth.booking.roomservice.controller;

import gr.uth.booking.roomservice.dto.RoomRequest;
import gr.uth.booking.roomservice.dto.RoomResponse;
import gr.uth.booking.roomservice.service.RoomService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @GetMapping
    public ResponseEntity<List<RoomResponse>> getAllRooms() {

        return ResponseEntity.ok(roomService.getAllRooms());
    }

    @PostMapping
    public ResponseEntity<?> createRoom(
            @RequestBody RoomRequest request) {

        try {
            return ResponseEntity
                    .status(HttpStatus.CREATED)
                    .body(roomService.createRoom(request));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteRoom(
            @PathVariable("id") Long id) {

        try {
            roomService.deleteRoom(id);

            return ResponseEntity.ok(
                    "Το δωμάτιο διαγράφηκε επιτυχώς!");

        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(e.getMessage());
        }
    }
}