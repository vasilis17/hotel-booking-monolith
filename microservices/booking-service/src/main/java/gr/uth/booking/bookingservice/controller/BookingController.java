package gr.uth.booking.bookingservice.controller;

import gr.uth.booking.bookingservice.dto.BookingRequest;
import gr.uth.booking.bookingservice.dto.BookingResponse;
import gr.uth.booking.bookingservice.dto.BookingStatusRequest;
import gr.uth.booking.bookingservice.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(
            BookingService bookingService
    ) {

        this.bookingService = bookingService;
    }

    // ==========================================
    // CREATE BOOKING
    // ==========================================

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(
            @RequestBody BookingRequest request,
            Principal principal
    ) {

        BookingResponse response =
                bookingService.createBooking(
                        request,
                        principal.getName()
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // ==========================================
    // GET USER BOOKINGS
    // ==========================================

    @GetMapping("/user")
    public ResponseEntity<List<BookingResponse>> getUserBookings(
            Principal principal
    ) {

        return ResponseEntity.ok(
                bookingService.getUserBookings(
                        principal.getName()
                )
        );
    }

    // ==========================================
    // UPDATE BOOKING STATUS
    // ==========================================

    @PutMapping("/{id}/status")
    public ResponseEntity<BookingResponse> updateBookingStatus(
            @PathVariable("id") Long bookingId,
            @RequestBody BookingStatusRequest request,
            Principal principal
    ) {

        return ResponseEntity.ok(
                bookingService.updateBookingStatus(
                        bookingId,
                        request.getStatus(),
                        principal.getName()
                )
        );
    }

    // ==========================================
    // CANCEL BOOKING
    // ==========================================

    @DeleteMapping("/{id}")
    public ResponseEntity<BookingResponse> cancelBooking(
            @PathVariable("id") Long bookingId,
            Principal principal
    ) {

        return ResponseEntity.ok(
                bookingService.cancelBooking(
                        bookingId,
                        principal.getName()
                )
        );
    }
}