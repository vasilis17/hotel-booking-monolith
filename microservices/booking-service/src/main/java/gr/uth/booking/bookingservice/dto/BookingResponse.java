package gr.uth.booking.bookingservice.dto;

import gr.uth.booking.bookingservice.model.BookingStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BookingResponse {

    private Long id;

    private UserResponse user;

    private RoomResponse room;

    private LocalDate checkInDate;

    private LocalDate checkoutDate;

    private double totalPrice;

    private BookingStatus status;
}