package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.repository.BookingRepository;
import gr.uth.booking.bookingservice.repository.BookingLockRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingTransactionServiceTests {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private BookingLockRepository bookingLockRepository;

    @InjectMocks
    private BookingTransactionService bookingTransactionService;

    private LocalDate checkIn;

    private LocalDate checkOut;

    private static final Long USER_ID = 1L;

    private static final Long ROOM_ID = 1L;

    private static final double TOTAL_PRICE = 150.0;

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        checkIn = LocalDate.now().plusDays(10);

        checkOut = checkIn.plusDays(3);
    }

    // ==========================================
    // TEST 1 - SUCCESSFUL BOOKING
    // ==========================================

    @Test
    void createBooking_WithoutOverlap_ShouldSucceed() {

        mockNoOverlappingBookings();

        when(bookingRepository.save(any(Booking.class)))
                .thenAnswer(invocation -> {

                    Booking booking = invocation.getArgument(0);

                    booking.setId(1L);

                    return booking;
                });

        Booking result = bookingTransactionService.createBooking(
                USER_ID,
                ROOM_ID,
                checkIn,
                checkOut,
                TOTAL_PRICE
        );

        assertNotNull(result);

        assertEquals(1L, result.getId());

        assertEquals(USER_ID, result.getUserId());

        assertEquals(ROOM_ID, result.getRoomId());

        assertEquals(checkIn, result.getCheckInDate());

        assertEquals(checkOut, result.getCheckoutDate());

        assertEquals(
                TOTAL_PRICE,
                result.getTotalPrice(),
                0.001
        );

        assertEquals(
                BookingStatus.PENDING,
                result.getStatus()
        );

        ArgumentCaptor<Booking> bookingCaptor =
                ArgumentCaptor.forClass(Booking.class);

        verify(bookingRepository).save(
                bookingCaptor.capture()
        );

        Booking savedBooking = bookingCaptor.getValue();

        assertEquals(
                BookingStatus.PENDING,
                savedBooking.getStatus()
        );

        verify(bookingLockRepository).lockRoom(ROOM_ID);
    }

    // ==========================================
    // TEST 2 - OVERLAPPING BOOKING
    // ==========================================

    @Test
    void createBooking_WithOverlap_ShouldFail() {

        Booking existingBooking = new Booking();

        existingBooking.setId(2L);
        existingBooking.setUserId(2L);
        existingBooking.setRoomId(ROOM_ID);
        existingBooking.setCheckInDate(checkIn);
        existingBooking.setCheckoutDate(checkOut);
        existingBooking.setStatus(BookingStatus.CONFIRMED);

        when(bookingRepository
                .findByRoomIdAndStatusNotAndCheckoutDateAfterAndCheckInDateBefore(
                        ROOM_ID,
                        BookingStatus.CANCELLED,
                        checkIn,
                        checkOut
                ))
                .thenReturn(List.of(existingBooking));

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingTransactionService.createBooking(
                        USER_ID,
                        ROOM_ID,
                        checkIn,
                        checkOut,
                        TOTAL_PRICE
                )
        );

        verify(bookingLockRepository).lockRoom(ROOM_ID);

        verify(bookingRepository, never())
                .save(any(Booking.class));
    }

    // ==========================================
    // TEST 3 - MULTIPLE OVERLAPPING BOOKINGS
    // ==========================================

    @Test
    void createBooking_WithMultipleOverlaps_ShouldFail() {

        Booking firstBooking = new Booking();

        firstBooking.setId(2L);
        firstBooking.setRoomId(ROOM_ID);
        firstBooking.setCheckInDate(checkIn.minusDays(2));
        firstBooking.setCheckoutDate(checkIn.plusDays(1));
        firstBooking.setStatus(BookingStatus.CONFIRMED);

        Booking secondBooking = new Booking();

        secondBooking.setId(3L);
        secondBooking.setRoomId(ROOM_ID);
        secondBooking.setCheckInDate(checkIn.plusDays(1));
        secondBooking.setCheckoutDate(checkOut.plusDays(2));
        secondBooking.setStatus(BookingStatus.PENDING);

        when(bookingRepository
                .findByRoomIdAndStatusNotAndCheckoutDateAfterAndCheckInDateBefore(
                        ROOM_ID,
                        BookingStatus.CANCELLED,
                        checkIn,
                        checkOut
                ))
                .thenReturn(
                        List.of(firstBooking, secondBooking)
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingTransactionService.createBooking(
                        USER_ID,
                        ROOM_ID,
                        checkIn,
                        checkOut,
                        TOTAL_PRICE
                )
        );

        verify(bookingRepository, never())
                .save(any(Booking.class));
    }

    // ==========================================
    // TEST 4 - ADVISORY LOCK EXECUTION ORDER
    // ==========================================

    @Test
    void createBooking_ShouldLockRoomBeforeCheckingOverlap() {

        mockNoOverlappingBookings();

        when(bookingRepository.save(any(Booking.class)))
                .thenAnswer(
                        invocation -> invocation.getArgument(0)
                );

        bookingTransactionService.createBooking(
                USER_ID,
                ROOM_ID,
                checkIn,
                checkOut,
                TOTAL_PRICE
        );

        InOrder inOrder = inOrder(
                bookingLockRepository,
                bookingRepository
        );

        inOrder.verify(bookingLockRepository)
                .lockRoom(ROOM_ID);

        inOrder.verify(bookingRepository)
                .findByRoomIdAndStatusNotAndCheckoutDateAfterAndCheckInDateBefore(
                        ROOM_ID,
                        BookingStatus.CANCELLED,
                        checkIn,
                        checkOut
                );

        inOrder.verify(bookingRepository)
                .save(any(Booking.class));
    }

    // ==========================================
    // TEST 5 - ROOM LOCK FAILURE
    // ==========================================

    @Test
    void createBooking_WhenRoomLockFails_ShouldAbort() {

        doThrow(new IllegalStateException("Room lock failed"))
                .when(bookingLockRepository)
                .lockRoom(ROOM_ID);

        assertThrows(
                IllegalStateException.class,
                () -> bookingTransactionService.createBooking(
                        USER_ID,
                        ROOM_ID,
                        checkIn,
                        checkOut,
                        TOTAL_PRICE
                )
        );

        verifyNoInteractions(bookingRepository);
    }

    // ==========================================
    // TEST 6 - EXISTING USER BOOKINGS
    // ==========================================

    @Test
    void getBookingsByUserId_WithExistingBookings_ShouldReturnList() {

        Booking firstBooking = new Booking();

        firstBooking.setId(1L);
        firstBooking.setUserId(USER_ID);

        Booking secondBooking = new Booking();

        secondBooking.setId(2L);
        secondBooking.setUserId(USER_ID);

        when(bookingRepository.findByUserId(USER_ID))
                .thenReturn(
                        List.of(firstBooking, secondBooking)
                );

        List<Booking> result =
                bookingTransactionService.getBookingsByUserId(
                        USER_ID
                );

        assertNotNull(result);

        assertEquals(2, result.size());

        assertEquals(1L, result.get(0).getId());

        assertEquals(2L, result.get(1).getId());

        verify(bookingRepository).findByUserId(USER_ID);
    }

    // ==========================================
    // TEST 7 - NO USER BOOKINGS
    // ==========================================

    @Test
    void getBookingsByUserId_WithoutBookings_ShouldReturnEmptyList() {

        when(bookingRepository.findByUserId(USER_ID))
                .thenReturn(List.of());

        List<Booking> result =
                bookingTransactionService.getBookingsByUserId(
                        USER_ID
                );

        assertNotNull(result);

        assertTrue(result.isEmpty());

        verify(bookingRepository).findByUserId(USER_ID);
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private void mockNoOverlappingBookings() {

        when(bookingRepository
                .findByRoomIdAndStatusNotAndCheckoutDateAfterAndCheckInDateBefore(
                        ROOM_ID,
                        BookingStatus.CANCELLED,
                        checkIn,
                        checkOut
                ))
                .thenReturn(List.of());
    }
}