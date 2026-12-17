package gr.uth.booking.bookingservice.integration;

import gr.uth.booking.bookingservice.client.UserClient;
import gr.uth.booking.bookingservice.config.TestDatabaseGuard;
import gr.uth.booking.bookingservice.dto.UserResponse;
import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.model.Review;
import gr.uth.booking.bookingservice.repository.BookingRepository;
import gr.uth.booking.bookingservice.repository.ReviewRepository;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(
        printOnlyOnFailure = true,
        print = MockMvcPrint.NONE
)
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@Transactional
class ReviewApiIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @MockitoBean
    private UserClient userClient;

    @Value("${app.jwtSecret}")
    private String jwtSecret;

    private String firstUserToken;

    private String secondUserToken;

    private static final Long FIRST_USER_ID = 1L;
    private static final Long SECOND_USER_ID = 2L;

    private static final Long FIRST_ROOM_ID = 1L;
    private static final Long SECOND_ROOM_ID = 2L;

    private static final String FIRST_EMAIL =
            "first@example.com";

    private static final String SECOND_EMAIL =
            "second@example.com";

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        firstUserToken = generateToken(FIRST_EMAIL);
        secondUserToken = generateToken(SECOND_EMAIL);

        when(userClient.getUserByEmail(FIRST_EMAIL))
                .thenReturn(new UserResponse(
                        FIRST_USER_ID,
                        "First User",
                        FIRST_EMAIL
                ));

        when(userClient.getUserByEmail(SECOND_EMAIL))
                .thenReturn(new UserResponse(
                        SECOND_USER_ID,
                        "Second User",
                        SECOND_EMAIL
                ));
    }

    // ==========================================
    // TEST 1 - VALID REVIEW
    // ==========================================

    @Test
    void createReview_WithValidRequest_ShouldReturn201()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                firstUserToken,
                booking.getId(),
                5,
                "Excellent stay"
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.comment")
                        .value("Excellent stay"))
                .andExpect(jsonPath("$.booking.id")
                        .value(booking.getId()));

        assertEquals(1L, reviewRepository.count());

        Review savedReview =
                reviewRepository.findAll().get(0);

        assertEquals(5, savedReview.getRating());

        assertEquals(
                "Excellent stay",
                savedReview.getComment()
        );

        assertEquals(
                booking.getId(),
                savedReview.getBooking().getId()
        );
    }

    // ==========================================
    // TEST 2 - MISSING JWT
    // ==========================================

    @Test
    void createReview_WithoutToken_ShouldReturn403()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        mockMvc.perform(
                post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewJson(
                                booking.getId(),
                                5,
                                "Excellent stay"
                        ))
        ).andExpect(status().isForbidden());

        assertEquals(0L, reviewRepository.count());

        verifyNoInteractions(userClient);
    }

    // ==========================================
    // TEST 3 - INVALID JWT
    // ==========================================

    @Test
    void createReview_WithInvalidToken_ShouldReturn403()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                "invalid-jwt-token",
                booking.getId(),
                5,
                "Excellent stay"
        ).andExpect(status().isForbidden());

        assertEquals(0L, reviewRepository.count());

        verifyNoInteractions(userClient);
    }

    // ==========================================
    // TEST 4 - DIFFERENT BOOKING OWNER
    // ==========================================

    @Test
    void createReview_WithDifferentOwner_ShouldReturn403()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                secondUserToken,
                booking.getId(),
                5,
                "Excellent stay"
        ).andExpect(status().isForbidden());

        assertEquals(0L, reviewRepository.count());
    }

    // ==========================================
    // TEST 5 - NONEXISTENT BOOKING
    // ==========================================

    @Test
    void createReview_WithNonexistentBooking_ShouldReturn400()
            throws Exception {

        createReview(
                firstUserToken,
                Long.MAX_VALUE,
                5,
                "Excellent stay"
        ).andExpect(status().isBadRequest());

        assertEquals(0L, reviewRepository.count());
    }

    // ==========================================
    // TEST 6 - PENDING BOOKING
    // ==========================================

    @Test
    void createReview_WithPendingBooking_ShouldReturn400()
            throws Exception {

        assertReviewRejectedForStatus(
                BookingStatus.PENDING
        );
    }

    // ==========================================
    // TEST 7 - CONFIRMED BOOKING
    // ==========================================

    @Test
    void createReview_WithConfirmedBooking_ShouldReturn400()
            throws Exception {

        assertReviewRejectedForStatus(
                BookingStatus.CONFIRMED
        );
    }

    // ==========================================
    // TEST 8 - CHECKED IN BOOKING
    // ==========================================

    @Test
    void createReview_WithCheckedInBooking_ShouldReturn400()
            throws Exception {

        assertReviewRejectedForStatus(
                BookingStatus.CHECKED_IN
        );
    }

    // ==========================================
    // TEST 9 - CANCELLED BOOKING
    // ==========================================

    @Test
    void createReview_WithCancelledBooking_ShouldReturn400()
            throws Exception {

        assertReviewRejectedForStatus(
                BookingStatus.CANCELLED
        );
    }

    // ==========================================
    // TEST 10 - DUPLICATE REVIEW
    // ==========================================

    @Test
    void createReview_WithExistingReview_ShouldReturn400()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                firstUserToken,
                booking.getId(),
                5,
                "First review"
        ).andExpect(status().isCreated());

        createReview(
                firstUserToken,
                booking.getId(),
                4,
                "Second review"
        ).andExpect(status().isBadRequest());

        assertEquals(1L, reviewRepository.count());

        Review savedReview =
                reviewRepository.findAll().get(0);

        assertEquals(
                "First review",
                savedReview.getComment()
        );
    }

    // ==========================================
    // TEST 11 - RATING BELOW MINIMUM
    // ==========================================

    @Test
    void createReview_WithRatingBelowMinimum_ShouldReturn400()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                firstUserToken,
                booking.getId(),
                0,
                "Invalid rating"
        ).andExpect(status().isBadRequest());

        assertEquals(0L, reviewRepository.count());
    }

    // ==========================================
    // TEST 12 - RATING ABOVE MAXIMUM
    // ==========================================

    @Test
    void createReview_WithRatingAboveMaximum_ShouldReturn400()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                firstUserToken,
                booking.getId(),
                6,
                "Invalid rating"
        ).andExpect(status().isBadRequest());

        assertEquals(0L, reviewRepository.count());
    }

    // ==========================================
    // TEST 13 - NULL RATING
    // ==========================================

    @Test
    void createReview_WithNullRating_ShouldReturn400()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                firstUserToken,
                booking.getId(),
                null,
                "Missing rating"
        ).andExpect(status().isBadRequest());

        assertEquals(0L, reviewRepository.count());
    }

    // ==========================================
    // TEST 14 - COMMENT TOO LONG
    // ==========================================

    @Test
    void createReview_WithLongComment_ShouldReturn400()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                firstUserToken,
                booking.getId(),
                5,
                "a".repeat(1001)
        ).andExpect(status().isBadRequest());

        assertEquals(0L, reviewRepository.count());
    }

    // ==========================================
    // TEST 15 - PUBLIC ROOM REVIEWS
    // ==========================================

    @Test
    void getRoomReviews_WithoutToken_ShouldReturn200()
            throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                firstUserToken,
                booking.getId(),
                5,
                "Excellent stay"
        ).andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/reviews/room/{roomId}", FIRST_ROOM_ID)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].rating").value(5))
                .andExpect(jsonPath("$[0].comment")
                        .value("Excellent stay"))
                .andExpect(jsonPath("$[0].booking.id")
                        .value(booking.getId()))
                .andExpect(jsonPath("$[0].booking.user")
                        .doesNotExist());
    }

    // ==========================================
    // TEST 16 - ROOM REVIEW ISOLATION
    // ==========================================

    @Test
    void getRoomReviews_ShouldReturnOnlyRequestedRoomReviews()
            throws Exception {

        Booking firstBooking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                BookingStatus.COMPLETED
        );

        Booking secondBooking = createBooking(
                SECOND_USER_ID,
                SECOND_ROOM_ID,
                BookingStatus.COMPLETED
        );

        createReview(
                firstUserToken,
                firstBooking.getId(),
                5,
                "First room review"
        ).andExpect(status().isCreated());

        createReview(
                secondUserToken,
                secondBooking.getId(),
                4,
                "Second room review"
        ).andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/reviews/room/{roomId}", FIRST_ROOM_ID)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].comment")
                        .value("First room review"));

        mockMvc.perform(
                        get("/api/reviews/room/{roomId}", SECOND_ROOM_ID)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].comment")
                        .value("Second room review"));

        assertEquals(2L, reviewRepository.count());
    }

    // ==========================================
    // TEST 17 - NO ROOM REVIEWS
    // ==========================================

    @Test
    void getRoomReviews_WithNoReviews_ShouldReturnEmptyList()
            throws Exception {

        mockMvc.perform(
                        get("/api/reviews/room/{roomId}", FIRST_ROOM_ID)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private Booking createBooking(
            Long userId,
            Long roomId,
            BookingStatus status
    ) {

        Booking booking = new Booking();

        booking.setUserId(userId);
        booking.setRoomId(roomId);
        booking.setTotalPrice(150.0);
        booking.setStatus(status);

        LocalDate today = LocalDate.now();

        switch (status) {

            case COMPLETED -> {
                booking.setCheckInDate(today.minusDays(6));
                booking.setCheckoutDate(today.minusDays(3));
            }

            case CHECKED_IN -> {
                booking.setCheckInDate(today.minusDays(1));
                booking.setCheckoutDate(today.plusDays(2));
            }

            default -> {
                booking.setCheckInDate(today.plusDays(10));
                booking.setCheckoutDate(today.plusDays(13));
            }
        }

        return bookingRepository.saveAndFlush(booking);
    }

    private void assertReviewRejectedForStatus(
            BookingStatus status
    ) throws Exception {

        Booking booking = createBooking(
                FIRST_USER_ID,
                FIRST_ROOM_ID,
                status
        );

        createReview(
                firstUserToken,
                booking.getId(),
                5,
                "Test review"
        ).andExpect(
                org.springframework.test.web.servlet.result
                        .MockMvcResultMatchers.status()
                        .isBadRequest()
        );

        assertEquals(0L, reviewRepository.count());
    }

    private String generateToken(String email) {

        Instant now = Instant.now();

        return Jwts.builder()
                .setSubject(email)
                .setIssuedAt(Date.from(now))
                .setExpiration(
                        Date.from(now.plusSeconds(3600))
                )
                .signWith(
                        Keys.hmacShaKeyFor(
                                Decoders.BASE64.decode(jwtSecret)
                        )
                )
                .compact();
    }

    private String reviewJson(
            Long bookingId,
            Integer rating,
            String comment
    ) {

        return """
                {
                    "bookingId": %d,
                    "rating": %s,
                    "comment": "%s"
                }
                """.formatted(
                bookingId,
                rating,
                comment
        );
    }

    private ResultActions createReview(
            String token,
            Long bookingId,
            Integer rating,
            String comment
    ) throws Exception {

        return mockMvc.perform(
                post("/api/reviews")
                        .header(
                                "Authorization",
                                "Bearer " + token
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reviewJson(
                                bookingId,
                                rating,
                                comment
                        ))
        );
    }
}