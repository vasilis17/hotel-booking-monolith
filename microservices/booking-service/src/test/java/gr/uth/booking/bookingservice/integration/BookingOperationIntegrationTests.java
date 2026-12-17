package gr.uth.booking.bookingservice.integration;

import gr.uth.booking.bookingservice.config.TestDatabaseGuard;
import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.model.BookingOperation;
import gr.uth.booking.bookingservice.model.OperationStatus;
import gr.uth.booking.bookingservice.model.OperationType;
import gr.uth.booking.bookingservice.repository.BookingRepository;
import gr.uth.booking.bookingservice.repository.BookingOperationRepository;
import gr.uth.booking.bookingservice.service.BookingOperationTransactionService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingOperationIntegrationTests {

    @Autowired
    private BookingOperationTransactionService transactionService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private BookingOperationRepository operationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;
    private static final Long ROOM_ID = 1L;

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        assertEquals(
                "booking_test_db",
                jdbcTemplate.queryForObject(
                        "SELECT current_database()",
                        String.class
                )
        );

        jdbcTemplate.update("DELETE FROM reviews");
        jdbcTemplate.update("DELETE FROM booking_operations");
        jdbcTemplate.update("DELETE FROM bookings");
    }

    // ==========================================
    // TEST 1 - PREPARE PAYMENT
    // ==========================================

    @Test
    void preparePayment_ShouldPersistPendingOperation() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        BookingOperation operation =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        assertNotNull(operation.getId());

        BookingOperation saved =
                findOperation(operation.getId());

        assertEquals(
                booking.getId(),
                saved.getBookingId()
        );

        assertEquals(
                OperationType.PAYMENT,
                saved.getType()
        );

        assertEquals(
                OperationStatus.PENDING,
                saved.getStatus()
        );

        assertMoney("150.00", saved.getAmount());

        assertEquals(
                BookingStatus.PENDING,
                findBooking(booking.getId()).getStatus()
        );

        assertEquals(1L, operationRepository.count());
    }

    // ==========================================
    // TEST 2 - PAYMENT PREPARATION IDEMPOTENCY
    // ==========================================

    @Test
    void preparePayment_WhenAlreadyPending_ShouldReuseOperation() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        BookingOperation first =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        BookingOperation second =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        assertEquals(first.getId(), second.getId());

        assertEquals(1L, operationRepository.count());
    }

    // ==========================================
    // TEST 3 - COMPLETE PAYMENT
    // ==========================================

    @Test
    void completePayment_ShouldConfirmBooking() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        BookingOperation operation =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        transactionService.completePayment(
                booking.getId(),
                operation.getId()
        );

        assertEquals(
                BookingStatus.CONFIRMED,
                findBooking(booking.getId()).getStatus()
        );

        assertEquals(
                OperationStatus.COMPLETED,
                findOperation(operation.getId()).getStatus()
        );
    }

    // ==========================================
    // TEST 4 - PAYMENT COMPLETION IDEMPOTENCY
    // ==========================================

    @Test
    void completePayment_WhenAlreadyCompleted_ShouldBeIdempotent() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        BookingOperation operation =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        transactionService.completePayment(
                booking.getId(),
                operation.getId()
        );

        assertDoesNotThrow(
                () -> transactionService.completePayment(
                        booking.getId(),
                        operation.getId()
                )
        );

        assertEquals(
                BookingStatus.CONFIRMED,
                findBooking(booking.getId()).getStatus()
        );

        assertEquals(
                OperationStatus.COMPLETED,
                findOperation(operation.getId()).getStatus()
        );

        assertEquals(1L, operationRepository.count());
    }

    // ==========================================
    // TEST 5 - PAYMENT OWNERSHIP
    // ==========================================

    @Test
    void preparePayment_WithDifferentOwner_ShouldFail() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        assertThrows(
                AccessDeniedException.class,
                () -> transactionService.preparePayment(
                        booking.getId(),
                        OTHER_USER_ID
                )
        );

        assertEquals(0L, operationRepository.count());

        assertEquals(
                BookingStatus.PENDING,
                findBooking(booking.getId()).getStatus()
        );
    }

    // ==========================================
    // TEST 6 - PAYMENT AND CANCELLATION CONFLICT
    // ==========================================

    @Test
    void prepareCancellation_WithPendingPayment_ShouldFail() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        BookingOperation payment =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.prepareCancellation(
                        booking.getId(),
                        USER_ID
                )
        );

        assertEquals(1L, operationRepository.count());

        assertEquals(
                OperationStatus.PENDING,
                findOperation(payment.getId()).getStatus()
        );

        assertEquals(
                BookingStatus.PENDING,
                findBooking(booking.getId()).getStatus()
        );
    }

    // ==========================================
    // TEST 7 - CANCEL UNPAID BOOKING
    // ==========================================

    @Test
    void prepareCancellation_WithUnpaidBooking_ShouldCompleteLocally() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        BookingOperation operation =
                transactionService.prepareCancellation(
                        booking.getId(),
                        USER_ID
                );

        assertEquals(
                OperationType.CANCELLATION,
                operation.getType()
        );

        assertEquals(
                OperationStatus.COMPLETED,
                findOperation(operation.getId()).getStatus()
        );

        Booking saved = findBooking(booking.getId());

        assertEquals(
                BookingStatus.CANCELLED,
                saved.getStatus()
        );

        assertEquals(
                0.0,
                saved.getTotalPrice(),
                0.001
        );

        assertMoney("0.00", operation.getAmount());
    }

    // ==========================================
    // TEST 8 - FULL REFUND PREPARATION
    // ==========================================

    @Test
    void prepareCancellation_WithEarlyCancellation_ShouldRetainZero() {

        Booking booking = createBooking(
                BookingStatus.CONFIRMED,
                10
        );

        BookingOperation operation =
                transactionService.prepareCancellation(
                        booking.getId(),
                        USER_ID
                );

        assertEquals(
                OperationType.CANCELLATION,
                operation.getType()
        );

        assertEquals(
                OperationStatus.PENDING,
                findOperation(operation.getId()).getStatus()
        );

        assertMoney("0.00", operation.getAmount());

        assertEquals(
                BookingStatus.CONFIRMED,
                findBooking(booking.getId()).getStatus()
        );
    }

    // ==========================================
    // TEST 9 - PARTIAL REFUND PREPARATION
    // ==========================================

    @Test
    void prepareCancellation_WithLateCancellation_ShouldRetainHalf() {

        Booking booking = createBooking(
                BookingStatus.CONFIRMED,
                1
        );

        BookingOperation operation =
                transactionService.prepareCancellation(
                        booking.getId(),
                        USER_ID
                );

        assertMoney("75.00", operation.getAmount());

        assertEquals(
                OperationStatus.PENDING,
                findOperation(operation.getId()).getStatus()
        );

        assertEquals(
                BookingStatus.CONFIRMED,
                findBooking(booking.getId()).getStatus()
        );
    }

    // ==========================================
    // TEST 10 - COMPLETE CANCELLATION
    // ==========================================

    @Test
    void completeCancellation_ShouldCancelBooking() {

        Booking booking = createBooking(
                BookingStatus.CONFIRMED,
                1
        );

        BookingOperation operation =
                transactionService.prepareCancellation(
                        booking.getId(),
                        USER_ID
                );

        transactionService.completeCancellation(
                booking.getId(),
                operation.getId()
        );

        Booking saved = findBooking(booking.getId());

        assertEquals(
                BookingStatus.CANCELLED,
                saved.getStatus()
        );

        assertEquals(
                75.0,
                saved.getTotalPrice(),
                0.001
        );

        assertEquals(
                OperationStatus.COMPLETED,
                findOperation(operation.getId()).getStatus()
        );
    }

    // ==========================================
    // TEST 11 - FAIL OPERATION
    // ==========================================

    @Test
    void failOperation_ShouldPersistFailedStatus() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        BookingOperation operation =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        transactionService.failOperation(
                booking.getId(),
                operation.getId()
        );

        assertEquals(
                OperationStatus.FAILED,
                findOperation(operation.getId()).getStatus()
        );

        assertEquals(
                BookingStatus.PENDING,
                findBooking(booking.getId()).getStatus()
        );
    }

    // ==========================================
    // TEST 12 - RETRY AFTER DEFINITIVE FAILURE
    // ==========================================

    @Test
    void preparePayment_AfterFailedOperation_ShouldCreateNewOperation() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        BookingOperation first =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        transactionService.failOperation(
                booking.getId(),
                first.getId()
        );

        BookingOperation second =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        assertNotEquals(first.getId(), second.getId());

        assertEquals(
                OperationStatus.FAILED,
                findOperation(first.getId()).getStatus()
        );

        assertEquals(
                OperationStatus.PENDING,
                findOperation(second.getId()).getStatus()
        );

        assertEquals(2L, operationRepository.count());
    }

    // ==========================================
    // TEST 13 - PARTIAL UNIQUE INDEX
    // ==========================================

    @Test
    void database_ShouldRejectSecondPendingOperation() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        transactionService.preparePayment(
                booking.getId(),
                USER_ID
        );

        BookingOperation duplicate =
                new BookingOperation();

        duplicate.setBookingId(booking.getId());
        duplicate.setType(OperationType.CANCELLATION);
        duplicate.setStatus(OperationStatus.PENDING);
        duplicate.setAmount(new BigDecimal("0.00"));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> operationRepository.saveAndFlush(duplicate)
        );

        assertEquals(1L, operationRepository.count());
    }

    // ==========================================
    // TEST 14 - FOREIGN KEY CONSTRAINT
    // ==========================================

    @Test
    void database_ShouldRejectOperationForNonexistentBooking() {

        BookingOperation operation =
                new BookingOperation();

        operation.setBookingId(Long.MAX_VALUE);
        operation.setType(OperationType.PAYMENT);
        operation.setStatus(OperationStatus.PENDING);
        operation.setAmount(new BigDecimal("150.00"));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> operationRepository.saveAndFlush(operation)
        );

        assertEquals(0L, operationRepository.count());
    }

    // ==========================================
    // TEST 15 - FIND PENDING OPERATIONS
    // ==========================================

    @Test
    void getPendingOperations_ShouldReturnOnlyEligibleOperations() {

        Booking firstBooking = createBooking(
                BookingStatus.PENDING,
                10
        );

        Booking secondBooking = createBooking(
                BookingStatus.PENDING,
                20
        );

        Booking thirdBooking = createBooking(
                BookingStatus.PENDING,
                30
        );

        BookingOperation first =
                transactionService.preparePayment(
                        firstBooking.getId(),
                        USER_ID
                );

        BookingOperation second =
                transactionService.preparePayment(
                        secondBooking.getId(),
                        USER_ID
                );

        BookingOperation third =
                transactionService.preparePayment(
                        thirdBooking.getId(),
                        USER_ID
                );

        transactionService.completePayment(
                secondBooking.getId(),
                second.getId()
        );

        makeOperationOld(first.getId());
        makeOperationOld(second.getId());

        var pending = transactionService.getPendingOperations(
                Instant.now().minusSeconds(30)
        );

        assertEquals(1, pending.size());

        assertEquals(
                first.getId(),
                pending.get(0).getId()
        );

        assertEquals(
                OperationStatus.PENDING,
                findOperation(third.getId()).getStatus()
        );
    }

    // ==========================================
    // TEST 16 - PREPARE RECOVERY ATTEMPT
    // ==========================================

    @Test
    void prepareRecoveryAttempt_ShouldUpdateTimestamp() {

        Booking booking = createBooking(
                BookingStatus.PENDING,
                10
        );

        BookingOperation operation =
                transactionService.preparePayment(
                        booking.getId(),
                        USER_ID
                );

        makeOperationOld(operation.getId());

        Instant cutoff = Instant.now().minusSeconds(30);

        Instant previousUpdatedAt =
                findOperation(operation.getId()).getUpdatedAt();

        var prepared =
                transactionService.prepareRecoveryAttempt(
                        booking.getId(),
                        operation.getId(),
                        cutoff
                );

        assertTrue(prepared.isPresent());

        BookingOperation saved =
                findOperation(operation.getId());

        assertTrue(
                saved.getUpdatedAt().isAfter(previousUpdatedAt)
        );

        assertTrue(
                saved.getUpdatedAt().isAfter(cutoff)
        );

        assertEquals(
                OperationStatus.PENDING,
                saved.getStatus()
        );

        var repeated =
                transactionService.prepareRecoveryAttempt(
                        booking.getId(),
                        operation.getId(),
                        cutoff
                );

        assertTrue(repeated.isEmpty());
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private Booking createBooking(
            BookingStatus status,
            int daysUntilCheckIn
    ) {

        Booking booking = new Booking();

        booking.setUserId(USER_ID);
        booking.setRoomId(ROOM_ID);
        booking.setStatus(status);
        booking.setTotalPrice(150.0);

        LocalDate checkIn =
                LocalDate.now().plusDays(daysUntilCheckIn);

        booking.setCheckInDate(checkIn);
        booking.setCheckoutDate(checkIn.plusDays(3));

        return bookingRepository.saveAndFlush(booking);
    }

    private Booking findBooking(Long bookingId) {

        return bookingRepository.findById(bookingId)
                .orElseThrow();
    }

    private BookingOperation findOperation(UUID operationId) {

        return operationRepository.findById(operationId)
                .orElseThrow();
    }

    private void assertMoney(
            String expected,
            BigDecimal actual
    ) {

        assertNotNull(actual);

        assertEquals(
                0,
                new BigDecimal(expected).compareTo(actual)
        );
    }

    private void makeOperationOld(UUID operationId) {

        jdbcTemplate.update(
                """
                UPDATE booking_operations
                SET updated_at =
                    CURRENT_TIMESTAMP - INTERVAL '120 seconds'
                WHERE id = ?
                """,
                operationId
        );
    }
}