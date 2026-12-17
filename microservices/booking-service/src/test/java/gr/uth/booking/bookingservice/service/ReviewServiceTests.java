package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.client.UserClient;
import gr.uth.booking.bookingservice.dto.ReviewRequest;
import gr.uth.booking.bookingservice.dto.ReviewResponse;
import gr.uth.booking.bookingservice.dto.UserResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTests {

    @Mock
    private ReviewTransactionService reviewTransactionService;

    @Mock
    private UserClient userClient;

    @InjectMocks
    private ReviewService reviewService;

    private ReviewRequest request;

    private UserResponse user;

    private static final String EMAIL = "test@example.com";

    private static final Long USER_ID = 1L;

    private static final Long BOOKING_ID = 1L;

    private static final Long ROOM_ID = 1L;

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        request = new ReviewRequest();

        request.setBookingId(BOOKING_ID);
        request.setRating(4);
        request.setComment("Very good experience.");

        user = new UserResponse(
                USER_ID,
                "Test User",
                EMAIL
        );
    }

    // ==========================================
    // TEST 1 - VALID REVIEW
    // ==========================================

    @Test
    void createReview_WithValidRequest_ShouldSucceed() {

        mockSuccessfulReview();

        ReviewResponse response =
                reviewService.createReview(request, EMAIL);

        assertNotNull(response);

        assertEquals(1L, response.getId());

        assertEquals(4, response.getRating());

        assertEquals(
                "Very good experience.",
                response.getComment()
        );

        verify(userClient).getUserByEmail(EMAIL);

        verify(reviewTransactionService).createReview(
                BOOKING_ID,
                USER_ID,
                4,
                "Very good experience."
        );
    }

    // ==========================================
    // TEST 2 - NULL REQUEST
    // ==========================================

    @Test
    void createReview_WithNullRequest_ShouldFail() {

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewService.createReview(null, EMAIL)
        );

        verifyNoInteractions(
                userClient,
                reviewTransactionService
        );
    }

    // ==========================================
    // TEST 3 - MISSING BOOKING ID
    // ==========================================

    @Test
    void createReview_WithMissingBookingId_ShouldFail() {

        request.setBookingId(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewService.createReview(request, EMAIL)
        );

        verifyNoInteractions(reviewTransactionService);
    }

    // ==========================================
    // TEST 4 - INVALID BOOKING ID
    // ==========================================

    @Test
    void createReview_WithInvalidBookingId_ShouldFail() {

        request.setBookingId(-1L);

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewService.createReview(request, EMAIL)
        );

        verifyNoInteractions(reviewTransactionService);
    }

    // ==========================================
    // TEST 5 - MISSING RATING
    // ==========================================

    @Test
    void createReview_WithMissingRating_ShouldFail() {

        request.setRating(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewService.createReview(request, EMAIL)
        );

        verifyNoInteractions(reviewTransactionService);
    }

    // ==========================================
    // TEST 6 - RATING BELOW MINIMUM
    // ==========================================

    @Test
    void createReview_WithRatingBelowOne_ShouldFail() {

        request.setRating(0);

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewService.createReview(request, EMAIL)
        );

        verifyNoInteractions(reviewTransactionService);
    }

    // ==========================================
    // TEST 7 - RATING ABOVE MAXIMUM
    // ==========================================

    @Test
    void createReview_WithRatingAboveFive_ShouldFail() {

        request.setRating(6);

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewService.createReview(request, EMAIL)
        );

        verifyNoInteractions(reviewTransactionService);
    }

    // ==========================================
    // TEST 8 - COMMENT TOO LONG
    // ==========================================

    @Test
    void createReview_WithCommentLongerThan1000_ShouldFail() {

        request.setComment("a".repeat(1001));

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewService.createReview(request, EMAIL)
        );

        verifyNoInteractions(reviewTransactionService);
    }

    // ==========================================
    // TEST 9 - MINIMUM VALID RATING
    // ==========================================

    @Test
    void createReview_WithRatingOne_ShouldSucceed() {

        request.setRating(1);

        mockSuccessfulReview();

        ReviewResponse response =
                reviewService.createReview(request, EMAIL);

        assertNotNull(response);

        assertEquals(1, response.getRating());

        verify(reviewTransactionService).createReview(
                BOOKING_ID,
                USER_ID,
                1,
                request.getComment()
        );
    }

    // ==========================================
    // TEST 10 - MAXIMUM VALID RATING
    // ==========================================

    @Test
    void createReview_WithRatingFive_ShouldSucceed() {

        request.setRating(5);

        mockSuccessfulReview();

        ReviewResponse response =
                reviewService.createReview(request, EMAIL);

        assertNotNull(response);

        assertEquals(5, response.getRating());

        verify(reviewTransactionService).createReview(
                BOOKING_ID,
                USER_ID,
                5,
                request.getComment()
        );
    }

    // ==========================================
    // TEST 11 - MAXIMUM COMMENT LENGTH
    // ==========================================

    @Test
    void createReview_WithExactly1000Characters_ShouldSucceed() {

        request.setComment("a".repeat(1000));

        mockSuccessfulReview();

        ReviewResponse response =
                reviewService.createReview(request, EMAIL);

        assertNotNull(response);

        assertEquals(1000, response.getComment().length());

        verify(reviewTransactionService).createReview(
                BOOKING_ID,
                USER_ID,
                request.getRating(),
                request.getComment()
        );
    }

    // ==========================================
    // TEST 12 - OPTIONAL COMMENT
    // ==========================================

    @Test
    void createReview_WithNullComment_ShouldSucceed() {

        request.setComment(null);

        mockSuccessfulReview();

        ReviewResponse response =
                reviewService.createReview(request, EMAIL);

        assertNotNull(response);

        assertNull(response.getComment());

        verify(reviewTransactionService).createReview(
                BOOKING_ID,
                USER_ID,
                request.getRating(),
                null
        );
    }

    // ==========================================
    // TEST 13 - EXISTING ROOM REVIEWS
    // ==========================================

    @Test
    void getReviewsByRoomId_WithExistingReviews_ShouldReturnList() {

        ReviewResponse firstReview = new ReviewResponse();

        firstReview.setId(1L);
        firstReview.setRating(5);
        firstReview.setComment("Excellent room.");

        ReviewResponse secondReview = new ReviewResponse();

        secondReview.setId(2L);
        secondReview.setRating(4);
        secondReview.setComment("Very good room.");

        when(reviewTransactionService.getReviewsByRoomId(ROOM_ID))
                .thenReturn(List.of(firstReview, secondReview));

        List<ReviewResponse> result =
                reviewService.getReviewsByRoomId(ROOM_ID);

        assertNotNull(result);

        assertEquals(2, result.size());

        assertEquals(5, result.get(0).getRating());

        assertEquals(4, result.get(1).getRating());

        verify(reviewTransactionService)
                .getReviewsByRoomId(ROOM_ID);
    }

    // ==========================================
    // TEST 14 - NO ROOM REVIEWS
    // ==========================================

    @Test
    void getReviewsByRoomId_WithoutReviews_ShouldReturnEmptyList() {

        when(reviewTransactionService.getReviewsByRoomId(ROOM_ID))
                .thenReturn(List.of());

        List<ReviewResponse> result =
                reviewService.getReviewsByRoomId(ROOM_ID);

        assertNotNull(result);

        assertTrue(result.isEmpty());

        verify(reviewTransactionService)
                .getReviewsByRoomId(ROOM_ID);
    }

    // ==========================================
    // TEST 15 - INVALID ROOM ID
    // ==========================================

    @Test
    void getReviewsByRoomId_WithInvalidRoomId_ShouldFail() {

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewService.getReviewsByRoomId(-1L)
        );

        verifyNoInteractions(reviewTransactionService);
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private void mockSuccessfulReview() {

        ReviewResponse response = new ReviewResponse();

        response.setId(1L);
        response.setRating(request.getRating());
        response.setComment(request.getComment());

        when(userClient.getUserByEmail(EMAIL))
                .thenReturn(user);

        when(reviewTransactionService.createReview(
                BOOKING_ID,
                USER_ID,
                request.getRating(),
                request.getComment()
        )).thenReturn(response);
    }
}