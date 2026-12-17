package gr.uth.booking.bookingservice.dto;

import gr.uth.booking.bookingservice.model.BookingStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse {

    private Long id;

    private Long bookingId;

    private BigDecimal amount;

    private BigDecimal refundedAmount;

    private String status;

    private Instant paidAt;

    private Instant refundedAt;

    private BookingStatus bookingStatus;

    private String currency;
}