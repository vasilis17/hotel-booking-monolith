package gr.uth.booking.roomservice.service;

import gr.uth.booking.roomservice.dto.RoomRequest;
import gr.uth.booking.roomservice.dto.RoomResponse;
import gr.uth.booking.roomservice.model.Room;
import gr.uth.booking.roomservice.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RoomServiceTests {

    @Mock
    private RoomRepository roomRepository;

    @InjectMocks
    private RoomService roomService;

    private Room room;
    private RoomRequest request;

    @BeforeEach
    void setUp() {

        room = new Room();
        room.setId(1L);
        room.setRoomNumber("101");
        room.setType("SINGLE");
        room.setPrice(50.0);
        room.setAvailable(true);

        request = new RoomRequest();
        request.setRoomNumber("101");
        request.setType("SINGLE");
        request.setPrice(50.0);
        request.setAvailable(true);
    }

    @Test
    void getAllRoomsSuccessfully() {

        when(roomRepository.findAll())
                .thenReturn(List.of(room));

        List<RoomResponse> result =
                roomService.getAllRooms();

        assertEquals(1, result.size());
        assertEquals("101", result.get(0).getRoomNumber());
        assertEquals(50.0, result.get(0).getPrice());
        assertTrue(result.get(0).isAvailable());
    }

    @Test
    void getRoomByIdSuccessfully() {

        when(roomRepository.findById(1L))
                .thenReturn(Optional.of(room));

        RoomResponse result =
                roomService.getRoomById(1L);

        assertEquals(1L, result.getId());
        assertEquals("101", result.getRoomNumber());
        assertEquals("SINGLE", result.getType());
        assertEquals(50.0, result.getPrice());
        assertTrue(result.isAvailable());
    }

    @Test
    void getNonExistingRoom() {

        when(roomRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> roomService.getRoomById(999L)
        );
    }

    @Test
    void createRoomSuccessfully() {

        when(roomRepository.findByRoomNumber("101"))
                .thenReturn(Optional.empty());

        when(roomRepository.save(any(Room.class)))
                .thenAnswer(invocation -> {
                    Room saved = invocation.getArgument(0);
                    saved.setId(1L);
                    return saved;
                });

        RoomResponse result =
                roomService.createRoom(request);

        assertEquals(1L, result.getId());
        assertEquals("101", result.getRoomNumber());
        assertEquals("SINGLE", result.getType());
        assertEquals(50.0, result.getPrice());
        assertTrue(result.isAvailable());

        verify(roomRepository).save(any(Room.class));
    }

    @Test
    void createRoomWithDuplicateRoomNumber() {

        when(roomRepository.findByRoomNumber("101"))
                .thenReturn(Optional.of(room));

        assertThrows(
                IllegalArgumentException.class,
                () -> roomService.createRoom(request)
        );

        verify(roomRepository, never())
                .save(any(Room.class));
    }

    @Test
    void createRoomWithInvalidPrice() {

        request.setPrice(-50.0);

        assertThrows(
                IllegalArgumentException.class,
                () -> roomService.createRoom(request)
        );

        verifyNoInteractions(roomRepository);
    }

    @Test
    void createRoomWithEmptyRoomNumber() {

        request.setRoomNumber("");

        assertThrows(
                IllegalArgumentException.class,
                () -> roomService.createRoom(request)
        );

        verifyNoInteractions(roomRepository);
    }

    @Test
    void createRoomWithEmptyType() {

        request.setType("");

        assertThrows(
                IllegalArgumentException.class,
                () -> roomService.createRoom(request)
        );

        verifyNoInteractions(roomRepository);
    }

    @Test
    void createRoomWithNullRequest() {

        assertThrows(
                IllegalArgumentException.class,
                () -> roomService.createRoom(null)
        );

        verifyNoInteractions(roomRepository);
    }

    @Test
    void createRoomWithNonFinitePrice() {

        request.setPrice(Double.NaN);

        assertThrows(
                IllegalArgumentException.class,
                () -> roomService.createRoom(request)
        );

        verifyNoInteractions(roomRepository);
    }

    @Test
    void deleteRoomSuccessfully() {

        when(roomRepository.existsById(1L))
                .thenReturn(true);

        roomService.deleteRoom(1L);

        verify(roomRepository).deleteById(1L);
    }

    @Test
    void deleteNonExistingRoom() {

        when(roomRepository.existsById(999L))
                .thenReturn(false);

        assertThrows(
                NoSuchElementException.class,
                () -> roomService.deleteRoom(999L)
        );

        verify(roomRepository, never())
                .deleteById(anyLong());
    }
}