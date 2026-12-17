package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.client.PaymentClient;
import gr.uth.booking.bookingservice.dto.PaymentExecutionRequest;
import gr.uth.booking.bookingservice.dto.RefundExecutionRequest;
import gr.uth.booking.bookingservice.dto.PaymentOperationResponse;
import gr.uth.booking.bookingservice.dto.PaymentResponse;
import gr.uth.booking.bookingservice.model.BookingOperation;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.model.OperationStatus;
import gr.uth.booking.bookingservice.model.OperationType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingOperationOrchestratorTests {

    @Mock
    private BookingOperationTransactionService transactionService;

    @Mock
    private PaymentClient paymentClient;

    @InjectMocks
    private BookingOperationOrchestrator orchestrator;

    private BookingOperation operation;

    private PaymentOperationResponse remoteResponse;

    private UUID operationId;

    private static final Long BOOKING_ID = 1L;
    private static final Long USER_ID = 1L;
    private static final Long PAYMENT_ID = 10L;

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

        operationId = UUID.randomUUID();

        operation = new BookingOperation();

        operation.setId(operationId);
        operation.setBookingId(BOOKING_ID);
        operation.setType(OperationType.PAYMENT);
        operation.setStatus(OperationStatus.PENDING);
        operation.setAmount(TOTAL_AMOUNT);

        remoteResponse = new PaymentOperationResponse();

        remoteResponse.setOperationId(operationId);
        remoteResponse.setPaymentId(PAYMENT_ID);
        remoteResponse.setBookingId(BOOKING_ID);
        remoteResponse.setOperationType(OperationType.PAYMENT);
        remoteResponse.setOperationStatus(OperationStatus.COMPLETED);
        remoteResponse.setAmount(TOTAL_AMOUNT);
        remoteResponse.setRefundedAmount(ZERO_AMOUNT);
        remoteResponse.setPaymentStatus("PAID");
        remoteResponse.setPaidAt(Instant.now());
    }

    // ==========================================
    // TEST 1 - SUCCESSFUL PAYMENT
    // ==========================================

    @Test
    void pay_WithValidResponse_ShouldCompletePayment() {

        mockPaymentPreparation();
        mockSuccessfulRemotePayment();

        PaymentResponse response =
                orchestrator.pay(BOOKING_ID, USER_ID);

        assertNotNull(response);

        assertEquals(PAYMENT_ID, response.getId());

        assertEquals(BOOKING_ID, response.getBookingId());

        assertMoneyEquals(
                TOTAL_AMOUNT,
                response.getAmount()
        );

        assertMoneyEquals(
                ZERO_AMOUNT,
                response.getRefundedAmount()
        );

        assertEquals("PAID", response.getStatus());

        assertEquals(
                BookingStatus.CONFIRMED,
                response.getBookingStatus()
        );

        assertEquals("EUR", response.getCurrency());

        ArgumentCaptor<PaymentExecutionRequest> captor =
                ArgumentCaptor.forClass(
                        PaymentExecutionRequest.class
                );

        InOrder inOrder = inOrder(
                transactionService,
                paymentClient
        );

        inOrder.verify(transactionService)
                .preparePayment(BOOKING_ID, USER_ID);

        inOrder.verify(paymentClient)
                .executePayment(captor.capture());

        inOrder.verify(transactionService)
                .completePayment(BOOKING_ID, operationId);

        PaymentExecutionRequest request =
                captor.getValue();

        assertEquals(
                operationId,
                request.getOperationId()
        );

        assertEquals(
                BOOKING_ID,
                request.getBookingId()
        );

        assertMoneyEquals(
                TOTAL_AMOUNT,
                request.getAmount()
        );
    }

    // ==========================================
    // TEST 2 - PAYMENT COMMUNICATION FAILURE
    // ==========================================

    @Test
    void pay_WhenPaymentServiceFails_ShouldNotCompleteOperation() {

        mockPaymentPreparation();

        doThrow(new IllegalStateException("Payment service unavailable"))
                .when(paymentClient)
                .executePayment(any(PaymentExecutionRequest.class));

        assertThrows(
                IllegalStateException.class,
                () -> orchestrator.pay(BOOKING_ID, USER_ID)
        );

        verifyNoOperationFinalization();
    }

    // ==========================================
    // TEST 3 - INCORRECT OPERATION UUID
    // ==========================================

    @Test
    void pay_WithIncorrectOperationId_ShouldRejectResponse() {

        remoteResponse.setOperationId(UUID.randomUUID());

        assertInvalidPaymentResponse();
    }

    // ==========================================
    // TEST 4 - INCORRECT BOOKING ID
    // ==========================================

    @Test
    void pay_WithIncorrectBookingId_ShouldRejectResponse() {

        remoteResponse.setBookingId(999L);

        assertInvalidPaymentResponse();
    }

    // ==========================================
    // TEST 5 - INCORRECT OPERATION TYPE
    // ==========================================

    @Test
    void pay_WithIncorrectOperationType_ShouldRejectResponse() {

        remoteResponse.setOperationType(
                OperationType.CANCELLATION
        );

        assertInvalidPaymentResponse();
    }

    // ==========================================
    // TEST 6 - INCOMPLETE REMOTE OPERATION
    // ==========================================

    @Test
    void pay_WithPendingRemoteOperation_ShouldRejectResponse() {

        remoteResponse.setOperationStatus(
                OperationStatus.PENDING
        );

        assertInvalidPaymentResponse();
    }

    // ==========================================
    // TEST 7 - INCORRECT PAYMENT AMOUNT
    // ==========================================

    @Test
    void pay_WithIncorrectAmount_ShouldRejectResponse() {

        remoteResponse.setAmount(
                new BigDecimal("100.00")
        );

        assertInvalidPaymentResponse();
    }

    // ==========================================
    // TEST 8 - UNPAID BOOKING CANCELLATION
    // ==========================================

    @Test
    void cancel_WithCompletedLocalCancellation_ShouldNotCallPaymentService() {

        operation.setType(OperationType.CANCELLATION);
        operation.setStatus(OperationStatus.COMPLETED);
        operation.setAmount(ZERO_AMOUNT);

        mockCancellationPreparation();

        assertDoesNotThrow(
                () -> orchestrator.cancel(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verifyNoInteractions(paymentClient);

        verify(transactionService, never())
                .completeCancellation(
                        anyLong(),
                        any(UUID.class)
                );
    }

    // ==========================================
    // TEST 9 - FULL REFUND
    // ==========================================

    @Test
    void cancel_WithFullRefund_ShouldCompleteCancellation() {

        configureCancellation(
                ZERO_AMOUNT,
                TOTAL_AMOUNT,
                "REFUNDED"
        );

        mockCancellationPreparation();
        mockSuccessfulRemoteRefund();

        orchestrator.cancel(BOOKING_ID, USER_ID);

        ArgumentCaptor<RefundExecutionRequest> captor =
                ArgumentCaptor.forClass(
                        RefundExecutionRequest.class
                );

        InOrder inOrder = inOrder(
                transactionService,
                paymentClient
        );

        inOrder.verify(transactionService)
                .prepareCancellation(BOOKING_ID, USER_ID);

        inOrder.verify(paymentClient)
                .executeRefund(captor.capture());

        inOrder.verify(transactionService)
                .completeCancellation(
                        BOOKING_ID,
                        operationId
                );

        RefundExecutionRequest request =
                captor.getValue();

        assertEquals(
                operationId,
                request.getOperationId()
        );

        assertEquals(
                BOOKING_ID,
                request.getBookingId()
        );

        assertMoneyEquals(
                ZERO_AMOUNT,
                request.getRetainedAmount()
        );
    }

    // ==========================================
    // TEST 10 - PARTIAL REFUND
    // ==========================================

    @Test
    void cancel_WithPartialRefund_ShouldCompleteCancellation() {

        configureCancellation(
                HALF_AMOUNT,
                HALF_AMOUNT,
                "PARTIALLY_REFUNDED"
        );

        mockCancellationPreparation();
        mockSuccessfulRemoteRefund();

        orchestrator.cancel(BOOKING_ID, USER_ID);

        ArgumentCaptor<RefundExecutionRequest> captor =
                ArgumentCaptor.forClass(
                        RefundExecutionRequest.class
                );

        verify(paymentClient)
                .executeRefund(captor.capture());

        assertMoneyEquals(
                HALF_AMOUNT,
                captor.getValue().getRetainedAmount()
        );

        verify(transactionService)
                .completeCancellation(
                        BOOKING_ID,
                        operationId
                );
    }

    // ==========================================
    // TEST 11 - INCORRECT REFUND AMOUNT
    // ==========================================

    @Test
    void cancel_WithIncorrectRefundAmount_ShouldRejectResponse() {

        configureCancellation(
                HALF_AMOUNT,
                new BigDecimal("100.00"),
                "PARTIALLY_REFUNDED"
        );

        mockCancellationPreparation();
        mockSuccessfulRemoteRefund();

        assertThrows(
                RuntimeException.class,
                () -> orchestrator.cancel(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verifyNoOperationFinalization();
    }

    // ==========================================
    // TEST 12 - REFUND COMMUNICATION FAILURE
    // ==========================================

    @Test
    void cancel_WhenPaymentServiceFails_ShouldNotCompleteCancellation() {

        configureCancellation(
                ZERO_AMOUNT,
                TOTAL_AMOUNT,
                "REFUNDED"
        );

        mockCancellationPreparation();

        doThrow(new IllegalStateException("Payment service unavailable"))
                .when(paymentClient)
                .executeRefund(any(RefundExecutionRequest.class));

        assertThrows(
                IllegalStateException.class,
                () -> orchestrator.cancel(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verifyNoOperationFinalization();
    }

    // ==========================================
    // TEST 13 - RECOVER EXISTING REMOTE OPERATION
    // ==========================================

    @Test
    void recoverOperation_WithExistingRemoteResult_ShouldCompletePayment() {

        when(paymentClient.getOperation(operationId))
                .thenReturn(Optional.of(remoteResponse));

        orchestrator.recoverOperation(operation);

        verify(paymentClient)
                .getOperation(operationId);

        verify(paymentClient, never())
                .executePayment(
                        any(PaymentExecutionRequest.class)
                );

        verify(transactionService)
                .completePayment(
                        BOOKING_ID,
                        operationId
                );
    }

    // ==========================================
    // TEST 14 - RETRY MISSING REMOTE OPERATION
    // ==========================================

    @Test
    void recoverOperation_WithMissingRemoteResult_ShouldRetryWithSameId() {

        when(paymentClient.getOperation(operationId))
                .thenReturn(Optional.empty());

        mockSuccessfulRemotePayment();

        orchestrator.recoverOperation(operation);

        ArgumentCaptor<PaymentExecutionRequest> captor =
                ArgumentCaptor.forClass(
                        PaymentExecutionRequest.class
                );

        InOrder inOrder = inOrder(
                paymentClient,
                transactionService
        );

        inOrder.verify(paymentClient)
                .getOperation(operationId);

        inOrder.verify(paymentClient)
                .executePayment(captor.capture());

        inOrder.verify(transactionService)
                .completePayment(
                        BOOKING_ID,
                        operationId
                );

        assertEquals(
                operationId,
                captor.getValue().getOperationId()
        );

        assertEquals(
                BOOKING_ID,
                captor.getValue().getBookingId()
        );

        assertMoneyEquals(
                TOTAL_AMOUNT,
                captor.getValue().getAmount()
        );
    }

    // ==========================================
    // TEST 15 - ALREADY COMPLETED OPERATION
    // ==========================================

    @Test
    void recoverOperation_WithCompletedOperation_ShouldDoNothing() {

        operation.setStatus(OperationStatus.COMPLETED);

        orchestrator.recoverOperation(operation);

        verifyNoInteractions(
                paymentClient,
                transactionService
        );
    }

    // ==========================================
    // HELPER METHODS
    // ==========================================

    private void mockPaymentPreparation() {

        when(transactionService.preparePayment(
                BOOKING_ID,
                USER_ID
        )).thenReturn(operation);
    }

    private void mockCancellationPreparation() {

        when(transactionService.prepareCancellation(
                BOOKING_ID,
                USER_ID
        )).thenReturn(operation);
    }

    private void mockSuccessfulRemotePayment() {

        when(paymentClient.executePayment(
                any(PaymentExecutionRequest.class)
        )).thenReturn(remoteResponse);
    }

    private void mockSuccessfulRemoteRefund() {

        when(paymentClient.executeRefund(
                any(RefundExecutionRequest.class)
        )).thenReturn(remoteResponse);
    }

    private void assertInvalidPaymentResponse() {

        mockPaymentPreparation();
        mockSuccessfulRemotePayment();

        assertThrows(
                RuntimeException.class,
                () -> orchestrator.pay(
                        BOOKING_ID,
                        USER_ID
                )
        );

        verifyNoOperationFinalization();
    }

    private void verifyNoOperationFinalization() {

        verify(transactionService, never())
                .completePayment(
                        anyLong(),
                        any(UUID.class)
                );

        verify(transactionService, never())
                .completeCancellation(
                        anyLong(),
                        any(UUID.class)
                );

        verify(transactionService, never())
                .failOperation(
                        anyLong(),
                        any(UUID.class)
                );
    }

    private void configureCancellation(
            BigDecimal retainedAmount,
            BigDecimal refundedAmount,
            String paymentStatus
    ) {

        operation.setType(OperationType.CANCELLATION);
        operation.setStatus(OperationStatus.PENDING);
        operation.setAmount(retainedAmount);

        remoteResponse.setOperationType(
                OperationType.CANCELLATION
        );

        remoteResponse.setRefundedAmount(refundedAmount);
        remoteResponse.setPaymentStatus(paymentStatus);
        remoteResponse.setRefundedAt(Instant.now());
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