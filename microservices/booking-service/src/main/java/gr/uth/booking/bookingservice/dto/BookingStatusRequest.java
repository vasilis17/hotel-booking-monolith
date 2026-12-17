package gr.uth.booking.bookingservice.dto;

import gr.uth.booking.bookingservice.model.BookingStatus;
import lombok.Data;

@Data
public class BookingStatusRequest {

    private BookingStatus status;
}