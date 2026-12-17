package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.client.PaymentClient;
import gr.uth.booking.bookingservice.client.ServiceCommunicationException;
import gr.uth.booking.bookingservice.dto.PaymentExecutionRequest;
import gr.uth.booking.bookingservice.dto.PaymentOperationResponse;
import gr.uth.booking.bookingservice.dto.PaymentResponse;
import gr.uth.booking.bookingservice.dto.RefundExecutionRequest;
import gr.uth.booking.bookingservice.model.BookingOperation;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.model.OperationStatus;
import gr.uth.booking.bookingservice.model.OperationType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

@Service
public class BookingOperationOrchestrator {

    private final BookingOperationTransactionService transactionService;
    private final PaymentClient paymentClient;

    public BookingOperationOrchestrator(
            BookingOperationTransactionService transactionService,
            PaymentClient paymentClient
    ) {
        this.transactionService = transactionService;
        this.paymentClient = paymentClient;
    }

    // ==========================================
    // PAYMENT
    // ==========================================

    public PaymentResponse pay(
            Long bookingId,
            Long userId
    ) {

        BookingOperation operation =
                transactionService.preparePayment(
                        bookingId,
                        userId
                );

        PaymentOperationResponse response =
                executeOperation(operation);

        completeOperation(operation, response);

        return toPaymentResponse(
                response,
                BookingStatus.CONFIRMED
        );
    }

    // ==========================================
    // CANCELLATION
    // ==========================================

    public void cancel(
            Long bookingId,
            Long userId
    ) {

        BookingOperation operation =
                transactionService.prepareCancellation(
                        bookingId,
                        userId
                );

        // Unpaid booking:
        // cancellation completed locally.

        if (operation.getStatus() == OperationStatus.COMPLETED) {
            return;
        }

        PaymentOperationResponse response =
                executeOperation(operation);

        completeOperation(operation, response);
    }

    // ==========================================
    // RECOVERY
    // ==========================================

    public void recoverOperation(
            BookingOperation operation
    ) {

        if (operation.getStatus() != OperationStatus.PENDING) {
            return;
        }

        Optional<PaymentOperationResponse> existingResponse =
                paymentClient.getOperation(
                        operation.getId()
                );

        PaymentOperationResponse response;

        if (existingResponse.isPresent()) {

            response = existingResponse.get();

        } else {

            // Retry using the original operation UUID.
            response = executeOperation(operation);
        }

        completeOperation(operation, response);
    }

    // ==========================================
    // REMOTE OPERATION EXECUTION
    // ==========================================

    private PaymentOperationResponse executeOperation(
            BookingOperation operation
    ) {

        return switch (operation.getType()) {

            case PAYMENT -> paymentClient.executePayment(
                    new PaymentExecutionRequest(
                            operation.getId(),
                            operation.getBookingId(),
                            operation.getAmount()
                    )
            );

            case CANCELLATION -> paymentClient.executeRefund(
                    new RefundExecutionRequest(
                            operation.getId(),
                            operation.getBookingId(),
                            operation.getAmount()
                    )
            );
        };
    }

    // ==========================================
    // OPERATION COMPLETION
    // ==========================================

    private void completeOperation(
            BookingOperation operation,
            PaymentOperationResponse response
    ) {

        validateOperationResponse(
                operation,
                response
        );

        switch (operation.getType()) {

            case PAYMENT ->
                    transactionService.completePayment(
                            operation.getBookingId(),
                            operation.getId()
                    );

            case CANCELLATION ->
                    transactionService.completeCancellation(
                            operation.getBookingId(),
                            operation.getId()
                    );
        }
    }

    // ==========================================
    // RESPONSE VALIDATION
    // ==========================================

    private void validateOperationResponse(
            BookingOperation operation,
            PaymentOperationResponse response
    ) {

        if (response == null) {

            throw new ServiceCommunicationException(
                    "Κενή απάντηση από το Payment Service."
            );
        }

        if (!Objects.equals(
                operation.getId(),
                response.getOperationId()
        )) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρο operation ID."
            );
        }

        if (!Objects.equals(
                operation.getBookingId(),
                response.getBookingId()
        )) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρο booking ID."
            );
        }

        if (operation.getType() != response.getOperationType()) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρος τύπος operation."
            );
        }

        if (response.getOperationStatus()
                != OperationStatus.COMPLETED) {

            throw new ServiceCommunicationException(
                    "Η payment operation δεν έχει ολοκληρωθεί."
            );
        }

        validatePaymentInformation(response);

        switch (operation.getType()) {

            case PAYMENT ->
                    validatePaymentResponse(
                            operation,
                            response
                    );

            case CANCELLATION ->
                    validateRefundResponse(
                            operation,
                            response
                    );
        }
    }

    // ==========================================
    // COMMON PAYMENT VALIDATION
    // ==========================================

    private void validatePaymentInformation(
            PaymentOperationResponse response
    ) {

        if (response.getPaymentId() == null
                || response.getPaymentId() <= 0) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρο payment ID."
            );
        }

        if (response.getAmount() == null
                || response.getAmount().signum() <= 0) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρο ποσό πληρωμής."
            );
        }

        if (response.getRefundedAmount() == null
                || response.getRefundedAmount().signum() < 0
                || response.getRefundedAmount()
                .compareTo(response.getAmount()) > 0) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρο ποσό επιστροφής."
            );
        }

        if (response.getPaidAt() == null) {

            throw new ServiceCommunicationException(
                    "Δεν υπάρχει ημερομηνία πληρωμής."
            );
        }
    }

    // ==========================================
    // PAYMENT RESPONSE VALIDATION
    // ==========================================

    private void validatePaymentResponse(
            BookingOperation operation,
            PaymentOperationResponse response
    ) {

        if (operation.getAmount()
                .compareTo(response.getAmount()) != 0) {

            throw new ServiceCommunicationException(
                    "Το ποσό πληρωμής δεν συμφωνεί."
            );
        }

        if (!"PAID".equals(response.getPaymentStatus())) {

            throw new ServiceCommunicationException(
                    "Η πληρωμή δεν βρίσκεται σε κατάσταση PAID."
            );
        }

        if (response.getRefundedAmount().signum() != 0
                || response.getRefundedAt() != null) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρα στοιχεία νέας πληρωμής."
            );
        }
    }

    // ==========================================
    // REFUND RESPONSE VALIDATION
    // ==========================================

    private void validateRefundResponse(
            BookingOperation operation,
            PaymentOperationResponse response
    ) {

        BigDecimal retainedAmount =
                response.getAmount()
                        .subtract(response.getRefundedAmount());

        if (operation.getAmount()
                .compareTo(retainedAmount) != 0) {

            throw new ServiceCommunicationException(
                    "Το ποσό χρέωσης ακύρωσης δεν συμφωνεί."
            );
        }

        String expectedPaymentStatus =
                retainedAmount.signum() == 0
                        ? "REFUNDED"
                        : "PARTIALLY_REFUNDED";

        if (!expectedPaymentStatus.equals(
                response.getPaymentStatus()
        )) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρη κατάσταση επιστροφής χρημάτων."
            );
        }

        if (response.getRefundedAt() == null) {

            throw new ServiceCommunicationException(
                    "Δεν υπάρχει ημερομηνία επιστροφής χρημάτων."
            );
        }
    }

    // ==========================================
    // PUBLIC RESPONSE MAPPING
    // ==========================================

    private PaymentResponse toPaymentResponse(
            PaymentOperationResponse response,
            BookingStatus bookingStatus
    ) {

        return new PaymentResponse(
                response.getPaymentId(),
                response.getBookingId(),
                response.getAmount(),
                response.getRefundedAmount(),
                response.getPaymentStatus(),
                response.getPaidAt(),
                response.getRefundedAt(),
                bookingStatus,
                "EUR"
        );
    }
}