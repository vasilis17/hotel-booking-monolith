package gr.uth.booking.bookingservice.integration;

import gr.uth.booking.bookingservice.client.UserClient;
import gr.uth.booking.bookingservice.client.RoomClient;
import gr.uth.booking.bookingservice.config.TestDatabaseGuard;
import gr.uth.booking.bookingservice.dto.UserResponse;
import gr.uth.booking.bookingservice.dto.RoomResponse;
import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.repository.BookingRepository;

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

import java.time.LocalDate;
import java.time.Instant;
import java.util.Date;
import java.util.NoSuchElementException;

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
class BookingApiIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingRepository bookingRepository;

    @MockitoBean
    private UserClient userClient;

    @MockitoBean
    private RoomClient roomClient;

    @Value("${app.jwtSecret}")
    private String jwtSecret;

    private String firstUserToken;

    private String secondUserToken;

    private LocalDate checkIn;

    private LocalDate checkOut;

    private static final Long FIRST_USER_ID = 1L;
    private static final Long SECOND_USER_ID = 2L;
    private static final Long ROOM_ID = 1L;

    private static final String FIRST_EMAIL =
            "first@example.com";

    private static final String SECOND_EMAIL =
            "second@example.com";

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        checkIn = LocalDate.now().plusDays(10);
        checkOut = checkIn.plusDays(3);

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

        when(roomClient.getRoomById(ROOM_ID))
                .thenReturn(new RoomResponse(
                        ROOM_ID,
                        "101",
                        "SINGLE",
                        50.0,
                        true
                ));
    }

    // ==========================================
    // TEST 1 - CREATE VALID BOOKING
    // ==========================================

    @Test
    void createBooking_WithValidRequest_ShouldReturn201()
            throws Exception {

        createBooking(
                firstUserToken,
                ROOM_ID,
                checkIn,
                checkOut
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.user.id").value(1))
                .andExpect(jsonPath("$.room.id").value(1))
                .andExpect(jsonPath("$.room.roomNumber").value("101"))
                .andExpect(jsonPath("$.totalPrice").value(150.0))
                .andExpect(jsonPath("$.status").value("PENDING"));

        assertEquals(1L, bookingRepository.count());

        Booking savedBooking =
                bookingRepository.findAll().get(0);

        assertEquals(
                FIRST_USER_ID,
                savedBooking.getUserId()
        );

        assertEquals(
                ROOM_ID,
                savedBooking.getRoomId()
        );

        assertEquals(
                BookingStatus.PENDING,
                savedBooking.getStatus()
        );

        assertEquals(
                150.0,
                savedBooking.getTotalPrice(),
                0.001
        );
    }

    // ==========================================
    // TEST 2 - MISSING JWT
    // ==========================================

    @Test
    void createBooking_WithoutToken_ShouldReturn403()
            throws Exception {

        mockMvc.perform(
                post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(
                                ROOM_ID,
                                checkIn,
                                checkOut
                        ))
        ).andExpect(status().isForbidden());

        assertEquals(0L, bookingRepository.count());

        verifyNoInteractions(userClient, roomClient);
    }

    // ==========================================
    // TEST 3 - INVALID JWT
    // ==========================================

    @Test
    void createBooking_WithInvalidToken_ShouldReturn403()
            throws Exception {

        createBooking(
                "invalid-jwt-token",
                ROOM_ID,
                checkIn,
                checkOut
        ).andExpect(status().isForbidden());

        assertEquals(0L, bookingRepository.count());

        verifyNoInteractions(userClient, roomClient);
    }

    // ==========================================
    // TEST 4 - PAST DATES
    // ==========================================

    @Test
    void createBooking_WithPastDates_ShouldReturn400()
            throws Exception {

        createBooking(
                firstUserToken,
                ROOM_ID,
                LocalDate.now().minusDays(5),
                LocalDate.now().minusDays(2)
        ).andExpect(status().isBadRequest());

        assertEquals(0L, bookingRepository.count());
    }

    // ==========================================
    // TEST 5 - INVALID DATE RANGE
    // ==========================================

    @Test
    void createBooking_WithInvalidDateRange_ShouldReturn400()
            throws Exception {

        createBooking(
                firstUserToken,
                ROOM_ID,
                checkIn,
                checkIn.minusDays(1)
        ).andExpect(status().isBadRequest());

        assertEquals(0L, bookingRepository.count());
    }

    // ==========================================
    // TEST 6 - NONEXISTENT ROOM
    // ==========================================

    @Test
    void createBooking_WithNonexistentRoom_ShouldReturn400()
            throws Exception {

        when(roomClient.getRoomById(999L))
                .thenThrow(new NoSuchElementException(
                        "Room not found"
                ));

        createBooking(
                firstUserToken,
                999L,
                checkIn,
                checkOut
        ).andExpect(status().isBadRequest());

        assertEquals(0L, bookingRepository.count());
    }

    // ==========================================
    // TEST 7 - UNAVAILABLE ROOM
    // ==========================================

    @Test
    void createBooking_WithUnavailableRoom_ShouldReturn400()
            throws Exception {

        when(roomClient.getRoomById(ROOM_ID))
                .thenReturn(new RoomResponse(
                        ROOM_ID,
                        "101",
                        "SINGLE",
                        50.0,
                        false
                ));

        createBooking(
                firstUserToken,
                ROOM_ID,
                checkIn,
                checkOut
        ).andExpect(status().isBadRequest());

        assertEquals(0L, bookingRepository.count());
    }

    // ==========================================
    // TEST 8 - OVERLAPPING BOOKINGS
    // ==========================================

    @Test
    void createBooking_WithOverlappingDates_ShouldReturn400()
            throws Exception {

        createBooking(
                firstUserToken,
                ROOM_ID,
                checkIn,
                checkOut
        ).andExpect(status().isCreated());

        createBooking(
                secondUserToken,
                ROOM_ID,
                checkIn.plusDays(1),
                checkOut.plusDays(1)
        ).andExpect(status().isBadRequest());

        assertEquals(1L, bookingRepository.count());
    }

    // ==========================================
    // TEST 9 - ADJACENT BOOKINGS
    // ==========================================

    @Test
    void createBooking_WithAdjacentDates_ShouldReturn201()
            throws Exception {

        createBooking(
                firstUserToken,
                ROOM_ID,
                checkIn,
                checkOut
        ).andExpect(status().isCreated());

        createBooking(
                secondUserToken,
                ROOM_ID,
                checkOut,
                checkOut.plusDays(3)
        ).andExpect(status().isCreated());

        assertEquals(2L, bookingRepository.count());
    }

    // ==========================================
    // TEST 10 - GET USER BOOKINGS
    // ==========================================

    @Test
    void getUserBookings_WithValidToken_ShouldReturn200()
            throws Exception {

        createBooking(
                firstUserToken,
                ROOM_ID,
                checkIn,
                checkOut
        ).andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/bookings/user")
                                .header(
                                        "Authorization",
                                        "Bearer " + firstUserToken
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].user.id").value(1))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].totalPrice").value(150.0));
    }

    // ==========================================
    // TEST 11 - USER ISOLATION
    // ==========================================

    @Test
    void getUserBookings_ShouldReturnOnlyOwnedBookings()
            throws Exception {

        createBooking(
                firstUserToken,
                ROOM_ID,
                checkIn,
                checkOut
        ).andExpect(status().isCreated());

        createBooking(
                secondUserToken,
                ROOM_ID,
                checkOut,
                checkOut.plusDays(3)
        ).andExpect(status().isCreated());

        mockMvc.perform(
                        get("/api/bookings/user")
                                .header(
                                        "Authorization",
                                        "Bearer " + firstUserToken
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].user.id").value(1));

        mockMvc.perform(
                        get("/api/bookings/user")
                                .header(
                                        "Authorization",
                                        "Bearer " + secondUserToken
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].user.id").value(2));
    }

    // ==========================================
    // TEST 12 - UNAUTHORIZED BOOKING RETRIEVAL
    // ==========================================

    @Test
    void getUserBookings_WithoutToken_ShouldReturn403()
            throws Exception {

        mockMvc.perform(
                get("/api/bookings/user")
        ).andExpect(status().isForbidden());
    }

    // ==========================================
    // TEST 13 - CANCEL UNPAID BOOKING
    // ==========================================

    @Test
    void cancelBooking_WithValidOwner_ShouldReturn200()
            throws Exception {

        Long bookingId = createInitialBooking();

        mockMvc.perform(
                        delete("/api/bookings/{id}", bookingId)
                                .header(
                                        "Authorization",
                                        "Bearer " + firstUserToken
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.totalPrice").value(0.0));

        Booking savedBooking =
                bookingRepository.findById(bookingId)
                        .orElseThrow();

        assertEquals(
                BookingStatus.CANCELLED,
                savedBooking.getStatus()
        );

        assertEquals(
                0.0,
                savedBooking.getTotalPrice(),
                0.001
        );
    }

    // ==========================================
    // TEST 14 - CANCEL ANOTHER USER'S BOOKING
    // ==========================================

    @Test
    void cancelBooking_WithDifferentOwner_ShouldReturn403()
            throws Exception {

        Long bookingId = createInitialBooking();

        mockMvc.perform(
                delete("/api/bookings/{id}", bookingId)
                        .header(
                                "Authorization",
                                "Bearer " + secondUserToken
                        )
        ).andExpect(status().isForbidden());

        Booking savedBooking =
                bookingRepository.findById(bookingId)
                        .orElseThrow();

        assertEquals(
                BookingStatus.PENDING,
                savedBooking.getStatus()
        );
    }

    // ==========================================
    // TEST 15 - CONFIRM WITHOUT PAYMENT
    // ==========================================

    @Test
    void updateBookingStatus_WithoutPayment_ShouldReturn400()
            throws Exception {

        Long bookingId = createInitialBooking();

        mockMvc.perform(
                put("/api/bookings/{id}/status", bookingId)
                        .header(
                                "Authorization",
                                "Bearer " + firstUserToken
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "status": "CONFIRMED"
                                }
                                """)
        ).andExpect(status().isBadRequest());

        Booking savedBooking =
                bookingRepository.findById(bookingId)
                        .orElseThrow();

        assertEquals(
                BookingStatus.PENDING,
                savedBooking.getStatus()
        );
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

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

    private String bookingJson(
            Long roomId,
            LocalDate checkIn,
            LocalDate checkOut
    ) {

        return """
                {
                    "roomId": %d,
                    "checkIn": "%s",
                    "checkOut": "%s"
                }
                """.formatted(
                roomId,
                checkIn,
                checkOut
        );
    }

    private ResultActions createBooking(
            String token,
            Long roomId,
            LocalDate checkIn,
            LocalDate checkOut
    ) throws Exception {

        return mockMvc.perform(
                post("/api/bookings")
                        .header(
                                "Authorization",
                                "Bearer " + token
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bookingJson(
                                roomId,
                                checkIn,
                                checkOut
                        ))
        );
    }

    private Long createInitialBooking()
            throws Exception {

        createBooking(
                firstUserToken,
                ROOM_ID,
                checkIn,
                checkOut
        ).andExpect(status().isCreated());

        return bookingRepository.findAll()
                .get(0)
                .getId();
    }
}