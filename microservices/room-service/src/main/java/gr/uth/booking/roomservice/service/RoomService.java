package gr.uth.booking.roomservice.service;

import gr.uth.booking.roomservice.dto.RoomRequest;
import gr.uth.booking.roomservice.dto.RoomResponse;
import gr.uth.booking.roomservice.model.Room;
import gr.uth.booking.roomservice.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class RoomService {

    private final RoomRepository roomRepository;

    public RoomService(RoomRepository roomRepository) {
        this.roomRepository = roomRepository;
    }

    @Transactional(readOnly = true)
    public List<RoomResponse> getAllRooms() {
        return roomRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public RoomResponse getRoomById(Long id) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() ->
                        new NoSuchElementException("Το δωμάτιο δεν βρέθηκε!"));

        return toResponse(room);
    }

    @Transactional
    public RoomResponse createRoom(RoomRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Τα στοιχεία του δωματίου είναι υποχρεωτικά!");
        }

        if (request.getRoomNumber() == null ||
                request.getRoomNumber().isBlank()) {
            throw new IllegalArgumentException(
                    "Ο αριθμός δωματίου είναι υποχρεωτικός!");
        }

        if (request.getType() == null ||
                request.getType().isBlank()) {
            throw new IllegalArgumentException(
                    "Ο τύπος δωματίου είναι υποχρεωτικός!");
        }

        if (!Double.isFinite(request.getPrice()) ||
                request.getPrice() <= 0) {
            throw new IllegalArgumentException(
                    "Η τιμή του δωματίου πρέπει να είναι θετική!");
        }

        if (roomRepository.findByRoomNumber(
                request.getRoomNumber()).isPresent()) {
            throw new IllegalArgumentException(
                    "Ο αριθμός δωματίου χρησιμοποιείται ήδη!");
        }

        Room room = new Room();

        room.setRoomNumber(request.getRoomNumber());
        room.setType(request.getType());
        room.setPrice(request.getPrice());
        room.setAvailable(request.isAvailable());

        return toResponse(roomRepository.save(room));
    }

    @Transactional
    public void deleteRoom(Long id) {

        if (!roomRepository.existsById(id)) {
            throw new NoSuchElementException(
                    "Το δωμάτιο δεν βρέθηκε!");
        }

        roomRepository.deleteById(id);
    }

    private RoomResponse toResponse(Room room) {

        return new RoomResponse(
                room.getId(),
                room.getRoomNumber(),
                room.getType(),
                room.getPrice(),
                room.isAvailable()
        );
    }
}