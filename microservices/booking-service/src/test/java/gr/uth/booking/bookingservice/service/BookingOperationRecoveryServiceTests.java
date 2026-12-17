package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.model.BookingOperation;
import gr.uth.booking.bookingservice.model.OperationStatus;
import gr.uth.booking.bookingservice.model.OperationType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingOperationRecoveryServiceTests {

    @Mock
    private BookingOperationTransactionService transactionService;

    @Mock
    private BookingOperationOrchestrator orchestrator;

    private BookingOperationRecoveryService recoveryService;

    private BookingOperation firstOperation;

    private BookingOperation secondOperation;

    private static final long MINIMUM_AGE_MS = 30000L;

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        recoveryService = new BookingOperationRecoveryService(
                transactionService,
                orchestrator,
                true,
                MINIMUM_AGE_MS
        );

        firstOperation = createOperation(
                1L,
                OperationType.PAYMENT
        );

        secondOperation = createOperation(
                2L,
                OperationType.CANCELLATION
        );
    }

    // ==========================================
    // TEST 1 - RECOVERY DISABLED
    // ==========================================

    @Test
    void recoverPendingOperations_WhenDisabled_ShouldDoNothing() {

        BookingOperationRecoveryService disabledService =
                new BookingOperationRecoveryService(
                        transactionService,
                        orchestrator,
                        false,
                        MINIMUM_AGE_MS
                );

        disabledService.recoverPendingOperations();

        verifyNoInteractions(
                transactionService,
                orchestrator
        );
    }

    // ==========================================
    // TEST 2 - NO PENDING OPERATIONS
    // ==========================================

    @Test
    void recoverPendingOperations_WithNoOperations_ShouldDoNothing() {

        when(transactionService.getPendingOperations(
                any(Instant.class)
        )).thenReturn(List.of());

        recoveryService.recoverPendingOperations();

        verify(transactionService)
                .getPendingOperations(any(Instant.class));

        verify(transactionService, never())
                .prepareRecoveryAttempt(
                        anyLong(),
                        any(UUID.class),
                        any(Instant.class)
                );

        verifyNoInteractions(orchestrator);
    }

    // ==========================================
    // TEST 3 - SINGLE PENDING OPERATION
    // ==========================================

    @Test
    void recoverPendingOperations_WithSingleOperation_ShouldRecoverIt() {

        mockPendingOperations(firstOperation);

        mockSuccessfulPreparation(firstOperation);

        recoveryService.recoverPendingOperations();

        InOrder inOrder = inOrder(
                transactionService,
                orchestrator
        );

        inOrder.verify(transactionService)
                .getPendingOperations(any(Instant.class));

        inOrder.verify(transactionService)
                .prepareRecoveryAttempt(
                        eq(firstOperation.getBookingId()),
                        eq(firstOperation.getId()),
                        any(Instant.class)
                );

        inOrder.verify(orchestrator)
                .recoverOperation(firstOperation);
    }

    // ==========================================
    // TEST 4 - MULTIPLE PENDING OPERATIONS
    // ==========================================

    @Test
    void recoverPendingOperations_WithMultipleOperations_ShouldRecoverAll() {

        mockPendingOperations(
                firstOperation,
                secondOperation
        );

        mockSuccessfulPreparation(firstOperation);

        mockSuccessfulPreparation(secondOperation);

        recoveryService.recoverPendingOperations();

        verify(orchestrator)
                .recoverOperation(firstOperation);

        verify(orchestrator)
                .recoverOperation(secondOperation);

        verifyNoMoreInteractions(orchestrator);
    }

    // ==========================================
    // TEST 5 - OPERATION NO LONGER ELIGIBLE
    // ==========================================

    @Test
    void recoverPendingOperations_WithIneligibleOperation_ShouldSkipIt() {

        mockPendingOperations(firstOperation);

        when(transactionService.prepareRecoveryAttempt(
                eq(firstOperation.getBookingId()),
                eq(firstOperation.getId()),
                any(Instant.class)
        )).thenReturn(Optional.empty());

        recoveryService.recoverPendingOperations();

        verify(transactionService)
                .prepareRecoveryAttempt(
                        eq(firstOperation.getBookingId()),
                        eq(firstOperation.getId()),
                        any(Instant.class)
                );

        verifyNoInteractions(orchestrator);
    }

    // ==========================================
    // TEST 6 - RECOVERY FAILURE
    // ==========================================

    @Test
    void recoverPendingOperations_WhenRecoveryFails_ShouldHandleException() {

        mockPendingOperations(firstOperation);

        mockSuccessfulPreparation(firstOperation);

        doThrow(new IllegalStateException(
                "Payment service unavailable"
        )).when(orchestrator)
                .recoverOperation(firstOperation);

        assertDoesNotThrow(
                () -> recoveryService.recoverPendingOperations()
        );

        verify(orchestrator)
                .recoverOperation(firstOperation);

        verify(transactionService, never())
                .failOperation(
                        anyLong(),
                        any(UUID.class)
                );
    }

    // ==========================================
    // TEST 7 - CONTINUE AFTER RECOVERY FAILURE
    // ==========================================

    @Test
    void recoverPendingOperations_WhenFirstOperationFails_ShouldContinue() {

        mockPendingOperations(
                firstOperation,
                secondOperation
        );

        mockSuccessfulPreparation(firstOperation);

        mockSuccessfulPreparation(secondOperation);

        doThrow(new IllegalStateException(
                "Temporary communication failure"
        )).when(orchestrator)
                .recoverOperation(firstOperation);

        assertDoesNotThrow(
                () -> recoveryService.recoverPendingOperations()
        );

        InOrder inOrder = inOrder(orchestrator);

        inOrder.verify(orchestrator)
                .recoverOperation(firstOperation);

        inOrder.verify(orchestrator)
                .recoverOperation(secondOperation);

        verify(transactionService, never())
                .failOperation(
                        anyLong(),
                        any(UUID.class)
                );
    }

    // ==========================================
    // TEST 8 - RECOVERY PREPARATION FAILURE
    // ==========================================

    @Test
    void recoverPendingOperations_WhenPreparationFails_ShouldContinue() {

        mockPendingOperations(
                firstOperation,
                secondOperation
        );

        when(transactionService.prepareRecoveryAttempt(
                eq(firstOperation.getBookingId()),
                eq(firstOperation.getId()),
                any(Instant.class)
        )).thenThrow(
                new IllegalStateException(
                        "Temporary database failure"
                )
        );

        mockSuccessfulPreparation(secondOperation);

        assertDoesNotThrow(
                () -> recoveryService.recoverPendingOperations()
        );

        verify(orchestrator, never())
                .recoverOperation(firstOperation);

        verify(orchestrator)
                .recoverOperation(secondOperation);
    }

    // ==========================================
    // TEST 9 - MINIMUM OPERATION AGE
    // ==========================================

    @Test
    void recoverPendingOperations_ShouldUseCorrectCutoff() {

        mockPendingOperations(firstOperation);

        mockSuccessfulPreparation(firstOperation);

        Instant beforeExecution = Instant.now();

        recoveryService.recoverPendingOperations();

        Instant afterExecution = Instant.now();

        ArgumentCaptor<Instant> queryCaptor =
                ArgumentCaptor.forClass(Instant.class);

        verify(transactionService)
                .getPendingOperations(
                        queryCaptor.capture()
                );

        Instant actualCutoff =
                queryCaptor.getValue();

        Instant earliestExpectedCutoff =
                beforeExecution.minusMillis(MINIMUM_AGE_MS);

        Instant latestExpectedCutoff =
                afterExecution.minusMillis(MINIMUM_AGE_MS);

        assertFalse(
                actualCutoff.isBefore(earliestExpectedCutoff)
        );

        assertFalse(
                actualCutoff.isAfter(latestExpectedCutoff)
        );

        verify(transactionService)
                .prepareRecoveryAttempt(
                        eq(firstOperation.getBookingId()),
                        eq(firstOperation.getId()),
                        eq(actualCutoff)
                );
    }

    // ==========================================
    // TEST 10 - INVALID MINIMUM AGE
    // ==========================================

    @Test
    void constructor_WithInvalidMinimumAge_ShouldFail() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new BookingOperationRecoveryService(
                        transactionService,
                        orchestrator,
                        true,
                        0L
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new BookingOperationRecoveryService(
                        transactionService,
                        orchestrator,
                        true,
                        -1000L
                )
        );
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private BookingOperation createOperation(
            Long bookingId,
            OperationType type
    ) {

        BookingOperation operation =
                new BookingOperation();

        operation.setId(UUID.randomUUID());
        operation.setBookingId(bookingId);
        operation.setType(type);
        operation.setStatus(OperationStatus.PENDING);

        operation.setAmount(
                new BigDecimal("150.00")
        );

        operation.setCreatedAt(
                Instant.now().minusSeconds(120)
        );

        operation.setUpdatedAt(
                Instant.now().minusSeconds(120)
        );

        return operation;
    }

    private void mockPendingOperations(
            BookingOperation... operations
    ) {

        when(transactionService.getPendingOperations(
                any(Instant.class)
        )).thenReturn(List.of(operations));
    }

    private void mockSuccessfulPreparation(
            BookingOperation operation
    ) {

        when(transactionService.prepareRecoveryAttempt(
                eq(operation.getBookingId()),
                eq(operation.getId()),
                any(Instant.class)
        )).thenReturn(Optional.of(operation));
    }
}