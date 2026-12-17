package gr.uth.booking.bookingservice.dto;

import gr.uth.booking.bookingservice.model.BookingStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class InternalBookingResponse {

    private Long id;

    private Long userId;

    private Long roomId;

    private double totalPrice;

    private BookingStatus status;
}