package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.client.UserClient;
import gr.uth.booking.bookingservice.dto.ReviewRequest;
import gr.uth.booking.bookingservice.dto.ReviewResponse;
import gr.uth.booking.bookingservice.dto.UserResponse;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ReviewService {

    private final ReviewTransactionService reviewTransactionService;
    private final UserClient userClient;

    public ReviewService(
            ReviewTransactionService reviewTransactionService,
            UserClient userClient
    ) {
        this.reviewTransactionService = reviewTransactionService;
        this.userClient = userClient;
    }

    public ReviewResponse createReview(
            ReviewRequest request,
            String email
    ) {

        validateReviewRequest(request);

        UserResponse user =
                userClient.getUserByEmail(email);

        return reviewTransactionService.createReview(
                request.getBookingId(),
                user.getId(),
                request.getRating(),
                request.getComment()
        );
    }

    public List<ReviewResponse> getReviewsByRoomId(
            Long roomId
    ) {

        if (roomId == null || roomId <= 0) {
            throw new IllegalArgumentException(
                    "Μη έγκυρο ID δωματίου."
            );
        }

        return reviewTransactionService
                .getReviewsByRoomId(roomId);
    }

    private void validateReviewRequest(
            ReviewRequest request
    ) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Τα στοιχεία της αξιολόγησης είναι υποχρεωτικά."
            );
        }

        if (request.getBookingId() == null
                || request.getBookingId() <= 0) {

            throw new IllegalArgumentException(
                    "Μη έγκυρο ID κράτησης."
            );
        }

        if (request.getRating() == null
                || request.getRating() < 1
                || request.getRating() > 5) {

            throw new IllegalArgumentException(
                    "Η βαθμολογία πρέπει να είναι από 1 έως 5."
            );
        }

        if (request.getComment() != null
                && request.getComment().length() > 1000) {

            throw new IllegalArgumentException(
                    "Το σχόλιο δεν μπορεί να ξεπερνά τους 1000 χαρακτήρες."
            );
        }
    }
}