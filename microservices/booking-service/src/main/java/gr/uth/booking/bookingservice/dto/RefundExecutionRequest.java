package gr.uth.booking.bookingservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefundExecutionRequest {

    private UUID operationId;

    private Long bookingId;

    private BigDecimal retainedAmount;
}