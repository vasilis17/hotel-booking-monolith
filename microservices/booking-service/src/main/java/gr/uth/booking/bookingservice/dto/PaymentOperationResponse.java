package gr.uth.booking.bookingservice.dto;

import gr.uth.booking.bookingservice.model.OperationStatus;
import gr.uth.booking.bookingservice.model.OperationType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentOperationResponse {

    private UUID operationId;

    private Long paymentId;

    private Long bookingId;

    private OperationType operationType;

    private OperationStatus operationStatus;

    private BigDecimal amount;

    private BigDecimal refundedAmount;

    private String paymentStatus;

    private Instant paidAt;

    private Instant refundedAt;
}