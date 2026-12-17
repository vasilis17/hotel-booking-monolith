package gr.uth.booking.bookingservice.controller;

import gr.uth.booking.bookingservice.dto.InternalBookingResponse;
import gr.uth.booking.bookingservice.dto.InternalPaymentRequest;
import gr.uth.booking.bookingservice.dto.PaymentResponse;
import gr.uth.booking.bookingservice.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/bookings")
public class InternalBookingController {

    private final BookingService bookingService;

    public InternalBookingController(
            BookingService bookingService
    ) {

        this.bookingService = bookingService;
    }

    // ==========================================
    // PROCESS PAYMENT
    // ==========================================

    @PostMapping("/payment")
    public ResponseEntity<PaymentResponse> processPayment(
            @RequestBody InternalPaymentRequest request
    ) {

        if (request.getEmail() == null
                || request.getEmail().isBlank()) {

            throw new IllegalArgumentException(
                    "Το email είναι υποχρεωτικό."
            );
        }

        PaymentResponse response =
                bookingService.processPayment(
                        request.getBookingId(),
                        request.getEmail()
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // ==========================================
    // GET BOOKING INFORMATION
    // ==========================================

    @GetMapping("/{id}")
    public ResponseEntity<InternalBookingResponse> getBooking(
            @PathVariable("id") Long bookingId,
            @RequestParam("email") String email
    ) {

        if (email.isBlank()) {

            throw new IllegalArgumentException(
                    "Το email είναι υποχρεωτικό."
            );
        }

        return ResponseEntity.ok(
                bookingService.getInternalBooking(
                        bookingId,
                        email
                )
        );
    }
}