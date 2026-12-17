package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.dto.BookingResponse;
import gr.uth.booking.bookingservice.dto.ReviewResponse;
import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.model.Review;
import gr.uth.booking.bookingservice.repository.BookingRepository;
import gr.uth.booking.bookingservice.repository.ReviewRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class ReviewTransactionService {

    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;

    public ReviewTransactionService(
            ReviewRepository reviewRepository,
            BookingRepository bookingRepository
    ) {
        this.reviewRepository = reviewRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional
    public ReviewResponse createReview(
            Long bookingId,
            Long userId,
            int rating,
            String comment
    ) {

        Booking booking = bookingRepository
                .findLockedById(bookingId)
                .orElseThrow(() -> new NoSuchElementException(
                        "Η κράτηση δεν βρέθηκε."
                ));

        if (!booking.getUserId().equals(userId)) {
            throw new AccessDeniedException(
                    "Δεν έχετε πρόσβαση σε αυτή την κράτηση."
            );
        }

        if (booking.getStatus() != BookingStatus.COMPLETED) {
            throw new IllegalArgumentException(
                    "Η αξιολόγηση επιτρέπεται μόνο σε ολοκληρωμένες κρατήσεις."
            );
        }

        if (reviewRepository.existsByBookingId(bookingId)) {
            throw new IllegalArgumentException(
                    "Υπάρχει ήδη αξιολόγηση για αυτή την κράτηση."
            );
        }

        Review review = new Review();

        review.setBooking(booking);
        review.setRating(rating);
        review.setComment(comment);

        Review savedReview = reviewRepository.save(review);

        return toResponse(savedReview);
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> getReviewsByRoomId(
            Long roomId
    ) {

        return reviewRepository.findByBookingRoomId(roomId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private ReviewResponse toResponse(Review review) {

        Booking booking = review.getBooking();

        BookingResponse bookingResponse = new BookingResponse(
                booking.getId(),
                null,
                null,
                booking.getCheckInDate(),
                booking.getCheckoutDate(),
                booking.getTotalPrice(),
                booking.getStatus()
        );

        return new ReviewResponse(
                review.getId(),
                review.getRating(),
                review.getComment(),
                bookingResponse
        );
    }
}