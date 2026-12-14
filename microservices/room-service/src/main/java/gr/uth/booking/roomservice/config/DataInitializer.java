package gr.uth.booking.roomservice.config;

import gr.uth.booking.roomservice.model.Room;
import gr.uth.booking.roomservice.repository.RoomRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DataInitializer {

    @Bean
    public CommandLineRunner initializeRooms(
            RoomRepository roomRepository) {

        return args -> {

            if (roomRepository.count() == 0) {

                Room room1 = new Room();
                room1.setRoomNumber("101");
                room1.setType("SINGLE");
                room1.setPrice(50.0);
                room1.setAvailable(true);

                Room room2 = new Room();
                room2.setRoomNumber("102");
                room2.setType("DOUBLE");
                room2.setPrice(80.0);
                room2.setAvailable(true);

                Room room3 = new Room();
                room3.setRoomNumber("201");
                room3.setType("SUITE");
                room3.setPrice(150.0);
                room3.setAvailable(true);

                roomRepository.saveAll(
                        java.util.List.of(room1, room2, room3)
                );

                System.out.println(
                        "Initial rooms inserted successfully.");
            }
        };
    }
}