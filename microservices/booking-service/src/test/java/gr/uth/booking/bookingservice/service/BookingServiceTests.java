package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.client.RoomClient;
import gr.uth.booking.bookingservice.client.UserClient;
import gr.uth.booking.bookingservice.dto.BookingRequest;
import gr.uth.booking.bookingservice.dto.BookingResponse;
import gr.uth.booking.bookingservice.dto.RoomResponse;
import gr.uth.booking.bookingservice.dto.UserResponse;
import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTests {

    @Mock
    private BookingTransactionService bookingTransactionService;

    @Mock
    private BookingOperationTransactionService operationTransactionService;

    @Mock
    private BookingOperationOrchestrator operationOrchestrator;

    @Mock
    private UserClient userClient;

    @Mock
    private RoomClient roomClient;

    @InjectMocks
    private BookingService bookingService;

    private BookingRequest request;

    private UserResponse user;

    private RoomResponse room;

    private LocalDate checkIn;

    private LocalDate checkOut;

    private static final String EMAIL = "test@example.com";

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        checkIn = LocalDate.now().plusDays(10);
        checkOut = checkIn.plusDays(3);

        request = new BookingRequest();

        request.setRoomId(1L);
        request.setCheckIn(checkIn);
        request.setCheckOut(checkOut);

        user = new UserResponse(
                1L,
                "Test User",
                EMAIL
        );

        room = new RoomResponse(
                1L,
                "101",
                "SINGLE",
                50.0,
                true
        );
    }

    // ==========================================
    // TEST 1 - VALID BOOKING
    // ==========================================

    @Test
    void createBooking_WithValidRequest_ShouldSucceed() {

        Booking booking = new Booking();

        booking.setId(1L);
        booking.setUserId(1L);
        booking.setRoomId(1L);
        booking.setCheckInDate(checkIn);
        booking.setCheckoutDate(checkOut);
        booking.setTotalPrice(150.0);
        booking.setStatus(BookingStatus.PENDING);

        when(userClient.getUserByEmail(EMAIL))
                .thenReturn(user);

        when(roomClient.getRoomById(1L))
                .thenReturn(room);

        when(bookingTransactionService.createBooking(
                1L,
                1L,
                checkIn,
                checkOut,
                150.0
        )).thenReturn(booking);

        BookingResponse response =
                bookingService.createBooking(request, EMAIL);

        assertNotNull(response);

        assertEquals(1L, response.getId());

        assertEquals(150.0, response.getTotalPrice(), 0.001);

        assertEquals(
                BookingStatus.PENDING,
                response.getStatus()
        );

        assertEquals(checkIn, response.getCheckInDate());

        assertEquals(checkOut, response.getCheckoutDate());

        assertEquals("101", response.getRoom().getRoomNumber());

        assertEquals(EMAIL, response.getUser().getEmail());

        verify(bookingTransactionService).createBooking(
                1L,
                1L,
                checkIn,
                checkOut,
                150.0
        );
    }

    // ==========================================
    // TEST 2 - NULL REQUEST
    // ==========================================

    @Test
    void createBooking_WithNullRequest_ShouldFail() {

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(null, EMAIL)
        );

        verifyNoInteractions(
                userClient,
                roomClient,
                bookingTransactionService
        );
    }

    // ==========================================
    // TEST 3 - INVALID ROOM ID
    // ==========================================

    @Test
    void createBooking_WithInvalidRoomId_ShouldFail() {

        request.setRoomId(-1L);

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(request, EMAIL)
        );

        verifyNoInteractions(bookingTransactionService);
    }

    // ==========================================
    // TEST 4 - MISSING CHECK-IN DATE
    // ==========================================

    @Test
    void createBooking_WithMissingCheckIn_ShouldFail() {

        request.setCheckIn(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(request, EMAIL)
        );

        verifyNoInteractions(bookingTransactionService);
    }

    // ==========================================
    // TEST 5 - MISSING CHECK-OUT DATE
    // ==========================================

    @Test
    void createBooking_WithMissingCheckOut_ShouldFail() {

        request.setCheckOut(null);

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(request, EMAIL)
        );

        verifyNoInteractions(bookingTransactionService);
    }

    // ==========================================
    // TEST 6 - INVALID DATE ORDER
    // ==========================================

    @Test
    void createBooking_WithCheckOutBeforeCheckIn_ShouldFail() {

        request.setCheckOut(checkIn.minusDays(1));

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(request, EMAIL)
        );

        verifyNoInteractions(bookingTransactionService);
    }

    // ==========================================
    // TEST 7 - SAME DATES
    // ==========================================

    @Test
    void createBooking_WithSameDates_ShouldFail() {

        request.setCheckOut(checkIn);

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(request, EMAIL)
        );

        verifyNoInteractions(bookingTransactionService);
    }

    // ==========================================
    // TEST 8 - PAST CHECK-IN DATE
    // ==========================================

    @Test
    void createBooking_WithPastCheckIn_ShouldFail() {

        request.setCheckIn(LocalDate.now().minusDays(1));

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(request, EMAIL)
        );

        verifyNoInteractions(bookingTransactionService);
    }

    // ==========================================
    // TEST 9 - MAXIMUM STAY
    // ==========================================

    @Test
    void createBooking_WithStayLongerThan30Nights_ShouldFail() {

        request.setCheckOut(checkIn.plusDays(31));

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(request, EMAIL)
        );

        verifyNoInteractions(bookingTransactionService);
    }

    // ==========================================
    // TEST 10 - UNAVAILABLE ROOM
    // ==========================================

    @Test
    void createBooking_WithUnavailableRoom_ShouldFail() {

        room.setAvailable(false);

        when(userClient.getUserByEmail(EMAIL))
                .thenReturn(user);

        when(roomClient.getRoomById(1L))
                .thenReturn(room);

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(request, EMAIL)
        );

        verifyNoInteractions(bookingTransactionService);
    }

    // ==========================================
    // TEST 11 - INVALID ROOM PRICE
    // ==========================================

    @Test
    void createBooking_WithInvalidRoomPrice_ShouldFail() {

        room.setPrice(-50.0);

        when(userClient.getUserByEmail(EMAIL))
                .thenReturn(user);

        when(roomClient.getRoomById(1L))
                .thenReturn(room);

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createBooking(request, EMAIL)
        );

        verifyNoInteractions(bookingTransactionService);
    }

    // ==========================================
    // TEST 12 - CONFIRMATION WITHOUT PAYMENT
    // ==========================================

    @Test
    void updateBookingStatus_WithoutPayment_ShouldFail() {

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.updateBookingStatus(
                        1L,
                        BookingStatus.CONFIRMED,
                        EMAIL
                )
        );

        verifyNoInteractions(
                operationTransactionService,
                operationOrchestrator
        );
    }
}