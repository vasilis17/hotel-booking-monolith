package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.model.BookingOperation;
import gr.uth.booking.bookingservice.model.OperationStatus;
import gr.uth.booking.bookingservice.model.OperationType;
import gr.uth.booking.bookingservice.repository.BookingRepository;
import gr.uth.booking.bookingservice.repository.BookingOperationRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingOperationTransactionServiceTests {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private BookingOperationRepository operationRepository;

    @InjectMocks
    private BookingOperationTransactionService transactionService;

    private Booking booking;

    private static final Long BOOKING_ID = 1L;
    private static final Long USER_ID = 1L;
    private static final Long ROOM_ID = 1L;

    private static final BigDecimal TOTAL_AMOUNT =
            new BigDecimal("150.00");

    private static final BigDecimal HALF_AMOUNT =
            new BigDecimal("75.00");

    private static final BigDecimal ZERO_AMOUNT =
            new BigDecimal("0.00");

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
                LocalDate.now().plusDays(10)
        );

        booking.setCheckoutDate(
                LocalDate.now().plusDays(13)
        );

        booking.setTotalPrice(150.0);
        booking.setStatus(BookingStatus.PENDING);
    }

    // ==========================================
    // TEST 1 - PREPARE PAYMENT
    // ==========================================

    @Test
    void preparePayment_WithValidBooking_ShouldSucceed() {

        mockOwnedBooking();
        mockNoPendingOperation();
        mockOperationSave();

        BookingOperation operation =
                transactionService.preparePayment(
                        BOOKING_ID,
                        USER_ID
                );

        assertNotNull(operation);
        assertNotNull(operation.getId());

        assertEquals(
                BOOKING_ID,
                operation.getBookingId()
        );

        assertEquals(
                OperationType.PAYMENT,
                operation.getType()
        );

        assertEquals(
                OperationStatus.PENDING,
                operation.getStatus()
        );

        assertMoneyEquals(
                TOTAL_AMOUNT,
                operation.getAmount()
        );

        assertEquals(
                BookingStatus.PENDING,
                booking.getStatus()
        );

        verify(operationRepository)
                .save(any(BookingOperation.class));
    }

    // ==========================================
    // TEST 2 - REUSE PENDING PAYMENT
    // ==========================================

    @Test
    void preparePayment_WithExistingOperation_ShouldReuseIt() {

        mockOwnedBooking();

        BookingOperation existingOperation =
                createOperation(
                        OperationType.PAYMENT,
                        OperationStatus.PENDING,
                        TOTAL_AMOUNT
                );

        mockPendingOperation(existingOperation);

        BookingOperation result =
                transactionService.preparePayment(
                        BOOKING_ID,
                        USER_ID
                );

        assertEquals(
                existingOperation.getId(),
                result.getId()
        );

        assertSame(existingOperation, result);

        verify(operationRepository, never())
                .save(any(BookingOperation.class));
    }

    // ==========================================
    // TEST 3 - PAYMENT DURING CANCELLATION
    // ==========================================

    @Test
    void preparePayment_WithPendingCancellation_ShouldFail() {

        mockOwnedBooking();

        BookingOperation cancellation =
                createOperation(
                        OperationType.CANCELLATION,
                        OperationStatus.PENDING,
                        ZERO_AMOUNT
                );

        mockPendingOperation(cancellation);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.preparePayment(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verify(operationRepository, never())
                .save(any(BookingOperation.class));
    }

    // ==========================================
    // TEST 4 - ALREADY CONFIRMED BOOKING
    // ==========================================

    @Test
    void preparePayment_WithConfirmedBooking_ShouldFail() {

        booking.setStatus(BookingStatus.CONFIRMED);

        mockOwnedBooking();

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.preparePayment(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verify(operationRepository, never())
                .save(any(BookingOperation.class));
    }

    // ==========================================
    // TEST 5 - INVALID OWNER
    // ==========================================

    @Test
    void preparePayment_WithDifferentOwner_ShouldFail() {

        booking.setUserId(999L);

        mockOwnedBooking();

        assertThrows(
                AccessDeniedException.class,
                () -> transactionService.preparePayment(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verifyNoInteractions(operationRepository);
    }

    // ==========================================
    // TEST 6 - INVALID PAYMENT AMOUNT
    // ==========================================

    @Test
    void preparePayment_WithInvalidAmount_ShouldFail() {

        booking.setTotalPrice(-150.0);

        mockOwnedBooking();

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.preparePayment(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verify(operationRepository, never())
                .save(any(BookingOperation.class));
    }

    // ==========================================
    // TEST 7 - FREE UNPAID CANCELLATION
    // ==========================================

    @Test
    void prepareCancellation_WithUnpaidBooking_ShouldCancelForFree() {

        mockOwnedBooking();
        mockNoPendingOperation();
        mockOperationSave();

        BookingOperation operation =
                transactionService.prepareCancellation(
                        BOOKING_ID,
                        USER_ID
                );

        assertEquals(
                OperationType.CANCELLATION,
                operation.getType()
        );

        assertEquals(
                OperationStatus.COMPLETED,
                operation.getStatus()
        );

        assertEquals(
                BookingStatus.CANCELLED,
                booking.getStatus()
        );

        assertMoneyEquals(
                ZERO_AMOUNT,
                operation.getAmount()
        );

        assertEquals(
                0.0,
                booking.getTotalPrice(),
                0.001
        );

        verify(bookingRepository).save(booking);
    }

    // ==========================================
    // TEST 8 - LATE UNPAID CANCELLATION
    // ==========================================

    @Test
    void prepareCancellation_WithLateUnpaidBooking_ShouldRetainHalf() {

        setLateCancellationDates();

        mockOwnedBooking();
        mockNoPendingOperation();
        mockOperationSave();

        BookingOperation operation =
                transactionService.prepareCancellation(
                        BOOKING_ID,
                        USER_ID
                );

        assertEquals(
                OperationStatus.COMPLETED,
                operation.getStatus()
        );

        assertEquals(
                BookingStatus.CANCELLED,
                booking.getStatus()
        );

        assertMoneyEquals(
                HALF_AMOUNT,
                operation.getAmount()
        );

        assertEquals(
                75.0,
                booking.getTotalPrice(),
                0.001
        );

        verify(bookingRepository).save(booking);
    }

    // ==========================================
    // TEST 9 - FULL REFUND PREPARATION
    // ==========================================

    @Test
    void prepareCancellation_WithPaidBooking_ShouldPrepareFullRefund() {

        booking.setStatus(BookingStatus.CONFIRMED);

        mockOwnedBooking();
        mockNoPendingOperation();
        mockOperationSave();

        BookingOperation operation =
                transactionService.prepareCancellation(
                        BOOKING_ID,
                        USER_ID
                );

        assertEquals(
                OperationType.CANCELLATION,
                operation.getType()
        );

        assertEquals(
                OperationStatus.PENDING,
                operation.getStatus()
        );

        assertMoneyEquals(
                ZERO_AMOUNT,
                operation.getAmount()
        );

        assertEquals(
                BookingStatus.CONFIRMED,
                booking.getStatus()
        );

        assertEquals(
                150.0,
                booking.getTotalPrice(),
                0.001
        );

        verify(bookingRepository, never())
                .save(any(Booking.class));
    }

    // ==========================================
    // TEST 10 - PARTIAL REFUND PREPARATION
    // ==========================================

    @Test
    void prepareCancellation_WithLatePaidBooking_ShouldPreparePartialRefund() {

        booking.setStatus(BookingStatus.CONFIRMED);

        setLateCancellationDates();

        mockOwnedBooking();
        mockNoPendingOperation();
        mockOperationSave();

        BookingOperation operation =
                transactionService.prepareCancellation(
                        BOOKING_ID,
                        USER_ID
                );

        assertEquals(
                OperationStatus.PENDING,
                operation.getStatus()
        );

        assertMoneyEquals(
                HALF_AMOUNT,
                operation.getAmount()
        );

        assertEquals(
                BookingStatus.CONFIRMED,
                booking.getStatus()
        );

        verify(bookingRepository, never())
                .save(any(Booking.class));
    }

    // ==========================================
    // TEST 11 - CANCELLATION DURING PAYMENT
    // ==========================================

    @Test
    void prepareCancellation_WithPendingPayment_ShouldFail() {

        mockOwnedBooking();

        BookingOperation payment =
                createOperation(
                        OperationType.PAYMENT,
                        OperationStatus.PENDING,
                        TOTAL_AMOUNT
                );

        mockPendingOperation(payment);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.prepareCancellation(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verify(operationRepository, never())
                .save(any(BookingOperation.class));
    }

    // ==========================================
    // TEST 12 - CANCELLATION AFTER CHECK-IN
    // ==========================================

    @Test
    void prepareCancellation_WithCheckedInBooking_ShouldFail() {

        booking.setStatus(BookingStatus.CHECKED_IN);

        mockOwnedBooking();

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.prepareCancellation(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verify(operationRepository, never())
                .save(any(BookingOperation.class));
    }

    // ==========================================
    // TEST 13 - COMPLETE PAYMENT
    // ==========================================

    @Test
    void completePayment_WithPendingOperation_ShouldConfirmBooking() {

        BookingOperation operation =
                createOperation(
                        OperationType.PAYMENT,
                        OperationStatus.PENDING,
                        TOTAL_AMOUNT
                );

        mockOwnedBooking();
        mockLockedOperation(operation);

        transactionService.completePayment(
                BOOKING_ID,
                operation.getId()
        );

        assertEquals(
                BookingStatus.CONFIRMED,
                booking.getStatus()
        );

        assertEquals(
                OperationStatus.COMPLETED,
                operation.getStatus()
        );

        verify(bookingRepository).save(booking);

        verify(operationRepository).save(operation);
    }

    // ==========================================
    // TEST 14 - COMPLETE CANCELLATION
    // ==========================================

    @Test
    void completeCancellation_WithPendingOperation_ShouldCancelBooking() {

        booking.setStatus(BookingStatus.CONFIRMED);

        BookingOperation operation =
                createOperation(
                        OperationType.CANCELLATION,
                        OperationStatus.PENDING,
                        HALF_AMOUNT
                );

        mockOwnedBooking();
        mockLockedOperation(operation);

        transactionService.completeCancellation(
                BOOKING_ID,
                operation.getId()
        );

        assertEquals(
                BookingStatus.CANCELLED,
                booking.getStatus()
        );

        assertEquals(
                OperationStatus.COMPLETED,
                operation.getStatus()
        );

        assertEquals(
                75.0,
                booking.getTotalPrice(),
                0.001
        );

        verify(bookingRepository).save(booking);

        verify(operationRepository).save(operation);
    }

    // ==========================================
    // TEST 15 - IDEMPOTENT COMPLETION
    // ==========================================

    @Test
    void completePayment_WithCompletedOperation_ShouldDoNothing() {

        booking.setStatus(BookingStatus.CONFIRMED);

        BookingOperation operation =
                createOperation(
                        OperationType.PAYMENT,
                        OperationStatus.COMPLETED,
                        TOTAL_AMOUNT
                );

        mockOwnedBooking();
        mockLockedOperation(operation);

        assertDoesNotThrow(
                () -> transactionService.completePayment(
                        BOOKING_ID,
                        operation.getId()
                )
        );

        assertEquals(
                BookingStatus.CONFIRMED,
                booking.getStatus()
        );

        assertEquals(
                OperationStatus.COMPLETED,
                operation.getStatus()
        );

        verify(bookingRepository, never())
                .save(any(Booking.class));

        verify(operationRepository, never())
                .save(any(BookingOperation.class));
    }

    // ==========================================
    // TEST 16 - FAILED OPERATION
    // ==========================================

    @Test
    void failOperation_WithPendingOperation_ShouldMarkAsFailed() {

        BookingOperation operation =
                createOperation(
                        OperationType.PAYMENT,
                        OperationStatus.PENDING,
                        TOTAL_AMOUNT
                );

        mockOwnedBooking();
        mockLockedOperation(operation);

        transactionService.failOperation(
                BOOKING_ID,
                operation.getId()
        );

        assertEquals(
                OperationStatus.FAILED,
                operation.getStatus()
        );

        assertEquals(
                BookingStatus.PENDING,
                booking.getStatus()
        );

        verify(operationRepository).save(operation);
    }

    // ==========================================
    // TEST 17 - VALID CHECK-IN
    // ==========================================

    @Test
    void updateBookingStatus_FromConfirmedToCheckedIn_ShouldSucceed() {

        booking.setStatus(BookingStatus.CONFIRMED);

        mockOwnedBooking();

        when(operationRepository.existsByBookingIdAndStatus(
                BOOKING_ID,
                OperationStatus.PENDING
        )).thenReturn(false);

        when(bookingRepository.save(booking))
                .thenReturn(booking);

        transactionService.updateBookingStatus(
                BOOKING_ID,
                USER_ID,
                BookingStatus.CHECKED_IN
        );

        assertEquals(
                BookingStatus.CHECKED_IN,
                booking.getStatus()
        );

        verify(bookingRepository).save(booking);
    }

    // ==========================================
    // TEST 18 - VALID CHECK-OUT
    // ==========================================

    @Test
    void updateBookingStatus_FromCheckedInToCompleted_ShouldSucceed() {

        booking.setStatus(BookingStatus.CHECKED_IN);

        mockOwnedBooking();

        when(operationRepository.existsByBookingIdAndStatus(
                BOOKING_ID,
                OperationStatus.PENDING
        )).thenReturn(false);

        when(bookingRepository.save(booking))
                .thenReturn(booking);

        transactionService.updateBookingStatus(
                BOOKING_ID,
                USER_ID,
                BookingStatus.COMPLETED
        );

        assertEquals(
                BookingStatus.COMPLETED,
                booking.getStatus()
        );

        verify(bookingRepository).save(booking);
    }

    // ==========================================
    // TEST 19 - INVALID STATUS TRANSITION
    // ==========================================

    @Test
    void updateBookingStatus_FromConfirmedToCompleted_ShouldFail() {

        booking.setStatus(BookingStatus.CONFIRMED);

        mockOwnedBooking();

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.updateBookingStatus(
                        BOOKING_ID,
                        USER_ID,
                        BookingStatus.COMPLETED
                )
        );

        assertEquals(
                BookingStatus.CONFIRMED,
                booking.getStatus()
        );

        verify(bookingRepository, never())
                .save(any(Booking.class));
    }

    // ==========================================
    // TEST 20 - PENDING OPERATION PROTECTION
    // ==========================================

    @Test
    void updateBookingStatus_WithPendingOperation_ShouldFail() {

        booking.setStatus(BookingStatus.CONFIRMED);

        mockOwnedBooking();

        when(operationRepository.existsByBookingIdAndStatus(
                BOOKING_ID,
                OperationStatus.PENDING
        )).thenReturn(true);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.updateBookingStatus(
                        BOOKING_ID,
                        USER_ID,
                        BookingStatus.CHECKED_IN
                )
        );

        assertEquals(
                BookingStatus.CONFIRMED,
                booking.getStatus()
        );

        verify(bookingRepository, never())
                .save(any(Booking.class));
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private void mockOwnedBooking() {

        when(bookingRepository.findLockedById(BOOKING_ID))
                .thenReturn(Optional.of(booking));
    }

    private void mockNoPendingOperation() {

        when(operationRepository.findFirstByBookingIdAndStatus(
                BOOKING_ID,
                OperationStatus.PENDING
        )).thenReturn(Optional.empty());
    }

    private void mockPendingOperation(
            BookingOperation operation
    ) {

        when(operationRepository.findFirstByBookingIdAndStatus(
                BOOKING_ID,
                OperationStatus.PENDING
        )).thenReturn(Optional.of(operation));
    }

    private void mockLockedOperation(
            BookingOperation operation
    ) {

        when(operationRepository.findLockedById(
                operation.getId()
        )).thenReturn(Optional.of(operation));
    }

    private void mockOperationSave() {

        when(operationRepository.save(
                any(BookingOperation.class)
        )).thenAnswer(invocation -> {

            BookingOperation operation =
                    invocation.getArgument(0);

            if (operation.getId() == null) {

                operation.setId(UUID.randomUUID());
            }

            return operation;
        });
    }

    private BookingOperation createOperation(
            OperationType type,
            OperationStatus status,
            BigDecimal amount
    ) {

        BookingOperation operation =
                new BookingOperation();

        operation.setId(UUID.randomUUID());
        operation.setBookingId(BOOKING_ID);
        operation.setType(type);
        operation.setStatus(status);
        operation.setAmount(amount);

        return operation;
    }

    private void setLateCancellationDates() {

        booking.setCheckInDate(
                LocalDate.now().plusDays(1)
        );

        booking.setCheckoutDate(
                LocalDate.now().plusDays(4)
        );
    }

    private void assertMoneyEquals(
            BigDecimal expected,
            BigDecimal actual
    ) {

        assertNotNull(actual);

        assertEquals(
                0,
                expected.compareTo(actual)
        );
    }
}