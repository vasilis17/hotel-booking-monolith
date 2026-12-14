package gr.uth.booking.roomservice.dto;

import lombok.Data;

@Data
public class RoomRequest {

    private String roomNumber;
    private String type;
    private double price;
    private boolean available = true;
}