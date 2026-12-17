package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.dto.ReviewResponse;
import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.model.Review;
import gr.uth.booking.bookingservice.repository.BookingRepository;
import gr.uth.booking.bookingservice.repository.ReviewRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewTransactionServiceTests {

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private BookingRepository bookingRepository;

    @InjectMocks
    private ReviewTransactionService reviewTransactionService;

    private Booking booking;

    private static final Long BOOKING_ID = 1L;

    private static final Long USER_ID = 1L;

    private static final Long ROOM_ID = 1L;

    private static final int RATING = 5;

    private static final String COMMENT = "Excellent experience.";

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        booking = new Booking();

        booking.setId(BOOKING_ID);
        booking.setUserId(USER_ID);
        booking.setRoomId(ROOM_ID);

        booking.setCheckInDate(
                LocalDate.now().minusDays(5)
        );

        booking.setCheckoutDate(
                LocalDate.now().minusDays(2)
        );

        booking.setTotalPrice(150.0);

        booking.setStatus(BookingStatus.COMPLETED);
    }

    // ==========================================
    // TEST 1 - VALID REVIEW
    // ==========================================

    @Test
    void createReview_WithCompletedBooking_ShouldSucceed() {

        mockSuccessfulReview();

        ReviewResponse response =
                reviewTransactionService.createReview(
                        BOOKING_ID,
                        USER_ID,
                        RATING,
                        COMMENT
                );

        assertNotNull(response);

        assertEquals(1L, response.getId());

        assertEquals(RATING, response.getRating());

        assertEquals(COMMENT, response.getComment());

        assertNotNull(response.getBooking());

        assertEquals(
                BOOKING_ID,
                response.getBooking().getId()
        );

        assertEquals(
                BookingStatus.COMPLETED,
                response.getBooking().getStatus()
        );

        verify(reviewRepository).save(any(Review.class));
    }

    // ==========================================
    // TEST 2 - BOOKING NOT FOUND
    // ==========================================

    @Test
    void createReview_WithNonExistingBooking_ShouldFail() {

        when(bookingRepository.findLockedById(BOOKING_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> reviewTransactionService.createReview(
                        BOOKING_ID,
                        USER_ID,
                        RATING,
                        COMMENT
                )
        );

        verifyNoInteractions(reviewRepository);
    }

    // ==========================================
    // TEST 3 - INVALID BOOKING OWNER
    // ==========================================

    @Test
    void createReview_WithDifferentOwner_ShouldFail() {

        booking.setUserId(999L);

        when(bookingRepository.findLockedById(BOOKING_ID))
                .thenReturn(Optional.of(booking));

        assertThrows(
                AccessDeniedException.class,
                () -> reviewTransactionService.createReview(
                        BOOKING_ID,
                        USER_ID,
                        RATING,
                        COMMENT
                )
        );

        verify(reviewRepository, never())
                .save(any(Review.class));
    }

    // ==========================================
    // TEST 4 - PENDING BOOKING
    // ==========================================

    @Test
    void createReview_WithPendingBooking_ShouldFail() {

        assertInvalidBookingStatus(
                BookingStatus.PENDING
        );
    }

    // ==========================================
    // TEST 5 - CONFIRMED BOOKING
    // ==========================================

    @Test
    void createReview_WithConfirmedBooking_ShouldFail() {

        assertInvalidBookingStatus(
                BookingStatus.CONFIRMED
        );
    }

    // ==========================================
    // TEST 6 - CHECKED-IN BOOKING
    // ==========================================

    @Test
    void createReview_WithCheckedInBooking_ShouldFail() {

        assertInvalidBookingStatus(
                BookingStatus.CHECKED_IN
        );
    }

    // ==========================================
    // TEST 7 - CANCELLED BOOKING
    // ==========================================

    @Test
    void createReview_WithCancelledBooking_ShouldFail() {

        assertInvalidBookingStatus(
                BookingStatus.CANCELLED
        );
    }

    // ==========================================
    // TEST 8 - DUPLICATE REVIEW
    // ==========================================

    @Test
    void createReview_WithExistingReview_ShouldFail() {

        when(bookingRepository.findLockedById(BOOKING_ID))
                .thenReturn(Optional.of(booking));

        when(reviewRepository.existsByBookingId(BOOKING_ID))
                .thenReturn(true);

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewTransactionService.createReview(
                        BOOKING_ID,
                        USER_ID,
                        RATING,
                        COMMENT
                )
        );

        verify(reviewRepository, never())
                .save(any(Review.class));
    }

    // ==========================================
    // TEST 9 - BOOKING LOCK EXECUTION ORDER
    // ==========================================

    @Test
    void createReview_ShouldLockBookingBeforeSaving() {

        mockSuccessfulReview();

        reviewTransactionService.createReview(
                BOOKING_ID,
                USER_ID,
                RATING,
                COMMENT
        );

        InOrder inOrder = inOrder(
                bookingRepository,
                reviewRepository
        );

        inOrder.verify(bookingRepository)
                .findLockedById(BOOKING_ID);

        inOrder.verify(reviewRepository)
                .existsByBookingId(BOOKING_ID);

        inOrder.verify(reviewRepository)
                .save(any(Review.class));
    }

    // ==========================================
    // TEST 10 - EXISTING ROOM REVIEWS
    // ==========================================

    @Test
    void getReviewsByRoomId_WithExistingReviews_ShouldReturnList() {

        Review firstReview = new Review();

        firstReview.setId(1L);
        firstReview.setRating(5);
        firstReview.setComment("Excellent room.");
        firstReview.setBooking(booking);

        Booking secondBooking = new Booking();

        secondBooking.setId(2L);
        secondBooking.setUserId(2L);
        secondBooking.setRoomId(ROOM_ID);
        secondBooking.setCheckInDate(
                LocalDate.now().minusDays(10)
        );
        secondBooking.setCheckoutDate(
                LocalDate.now().minusDays(7)
        );
        secondBooking.setTotalPrice(150.0);
        secondBooking.setStatus(BookingStatus.COMPLETED);

        Review secondReview = new Review();

        secondReview.setId(2L);
        secondReview.setRating(4);
        secondReview.setComment("Very good room.");
        secondReview.setBooking(secondBooking);

        when(reviewRepository.findByBookingRoomId(ROOM_ID))
                .thenReturn(
                        List.of(firstReview, secondReview)
                );

        List<ReviewResponse> result =
                reviewTransactionService.getReviewsByRoomId(
                        ROOM_ID
                );

        assertNotNull(result);

        assertEquals(2, result.size());

        assertEquals(5, result.get(0).getRating());

        assertEquals(4, result.get(1).getRating());

        assertEquals(
                BOOKING_ID,
                result.get(0).getBooking().getId()
        );

        verify(reviewRepository)
                .findByBookingRoomId(ROOM_ID);
    }

    // ==========================================
    // TEST 11 - NO ROOM REVIEWS
    // ==========================================

    @Test
    void getReviewsByRoomId_WithoutReviews_ShouldReturnEmptyList() {

        when(reviewRepository.findByBookingRoomId(ROOM_ID))
                .thenReturn(List.of());

        List<ReviewResponse> result =
                reviewTransactionService.getReviewsByRoomId(
                        ROOM_ID
                );

        assertNotNull(result);

        assertTrue(result.isEmpty());

        verify(reviewRepository)
                .findByBookingRoomId(ROOM_ID);
    }

    // ==========================================
    // TEST 12 - REVIEW RESPONSE PRIVACY
    // ==========================================

    @Test
    void getReviewsByRoomId_ShouldNotExposeUserDetails() {

        Review review = new Review();

        review.setId(1L);
        review.setRating(RATING);
        review.setComment(COMMENT);
        review.setBooking(booking);

        when(reviewRepository.findByBookingRoomId(ROOM_ID))
                .thenReturn(List.of(review));

        List<ReviewResponse> result =
                reviewTransactionService.getReviewsByRoomId(
                        ROOM_ID
                );

        assertEquals(1, result.size());

        ReviewResponse response = result.get(0);

        assertNotNull(response.getBooking());

        assertNull(response.getBooking().getUser());

        assertNull(response.getBooking().getRoom());

        assertEquals(
                booking.getCheckInDate(),
                response.getBooking().getCheckInDate()
        );

        assertEquals(
                booking.getCheckoutDate(),
                response.getBooking().getCheckoutDate()
        );
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private void mockSuccessfulReview() {

        when(bookingRepository.findLockedById(BOOKING_ID))
                .thenReturn(Optional.of(booking));

        when(reviewRepository.existsByBookingId(BOOKING_ID))
                .thenReturn(false);

        when(reviewRepository.save(any(Review.class)))
                .thenAnswer(invocation -> {

                    Review review = invocation.getArgument(0);

                    review.setId(1L);

                    return review;
                });
    }

    private void assertInvalidBookingStatus(
            BookingStatus status
    ) {

        booking.setStatus(status);

        when(bookingRepository.findLockedById(BOOKING_ID))
                .thenReturn(Optional.of(booking));

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewTransactionService.createReview(
                        BOOKING_ID,
                        USER_ID,
                        RATING,
                        COMMENT
                )
        );

        verify(reviewRepository, never())
                .save(any(Review.class));
    }
}