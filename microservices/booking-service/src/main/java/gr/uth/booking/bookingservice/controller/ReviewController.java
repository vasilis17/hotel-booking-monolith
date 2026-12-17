package gr.uth.booking.bookingservice.controller;

import gr.uth.booking.bookingservice.dto.ReviewRequest;
import gr.uth.booking.bookingservice.dto.ReviewResponse;
import gr.uth.booking.bookingservice.service.ReviewService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(
            ReviewService reviewService
    ) {
        this.reviewService = reviewService;
    }

    @PostMapping
    public ResponseEntity<ReviewResponse> createReview(
            @RequestBody ReviewRequest request,
            Principal principal
    ) {

        ReviewResponse response =
                reviewService.createReview(
                        request,
                        principal.getName()
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping("/room/{roomId}")
    public ResponseEntity<List<ReviewResponse>> getReviewsByRoomId(
            @PathVariable("roomId") Long roomId
    ) {

        List<ReviewResponse> reviews =
                reviewService.getReviewsByRoomId(roomId);

        return ResponseEntity.ok(reviews);
    }
}