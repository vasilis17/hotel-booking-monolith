package gr.uth.booking.roomservice.service;

import gr.uth.booking.roomservice.repository.RoomRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(
        printOnlyOnFailure = true,
        print = MockMvcPrint.NONE
)
@Transactional
class RoomServiceApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RoomRepository roomRepository;

    @Value("${app.internalApiKey}")
    private String internalApiKey;

    @Test
    void contextLoads() {
        assertNotNull(mockMvc);
        assertNotNull(roomRepository);
    }

    @Test
    void initialRoomsExist() {

        assertTrue(
                roomRepository.findByRoomNumber("101").isPresent()
        );

        assertTrue(
                roomRepository.findByRoomNumber("102").isPresent()
        );

        assertTrue(
                roomRepository.findByRoomNumber("201").isPresent()
        );
    }

    @Test
    void getAllRoomsWithoutAuthentication() throws Exception {

        mockMvc.perform(get("/api/rooms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void getInternalRoomWithValidApiKey() throws Exception {

        Long roomId = roomRepository
                .findByRoomNumber("101")
                .orElseThrow()
                .getId();

        mockMvc.perform(
                        get("/internal/rooms/{id}", roomId)
                                .header(
                                        "X-Internal-Api-Key",
                                        internalApiKey
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(roomId))
                .andExpect(jsonPath("$.roomNumber").value("101"))
                .andExpect(jsonPath("$.type").value("SINGLE"))
                .andExpect(jsonPath("$.price").value(50.0))
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    void getInternalRoomWithoutApiKey() throws Exception {

        mockMvc.perform(get("/internal/rooms/1"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getInternalRoomWithInvalidApiKey() throws Exception {

        mockMvc.perform(
                        get("/internal/rooms/1")
                                .header(
                                        "X-Internal-Api-Key",
                                        "invalid-api-key"
                                )
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void getNonExistingInternalRoom() throws Exception {

        mockMvc.perform(
                        get("/internal/rooms/{id}", Long.MAX_VALUE)
                                .header(
                                        "X-Internal-Api-Key",
                                        internalApiKey
                                )
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void createRoomIsForbidden() throws Exception {

        long initialCount = roomRepository.count();

        mockMvc.perform(
                        post("/api/rooms")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "roomNumber": "999",
                                            "type": "DOUBLE",
                                            "price": 100.0,
                                            "available": true
                                        }
                                        """)
                )
                .andExpect(status().isForbidden());

        assertEquals(initialCount, roomRepository.count());
    }

    @Test
    void deleteRoomIsForbidden() throws Exception {

        Long roomId = roomRepository
                .findByRoomNumber("101")
                .orElseThrow()
                .getId();

        mockMvc.perform(
                        delete("/api/rooms/{id}", roomId)
                )
                .andExpect(status().isForbidden());

        assertTrue(roomRepository.existsById(roomId));
    }

    @Test
    void internalApiKeyCannotCreatePublicRoom() throws Exception {

        mockMvc.perform(
                        post("/api/rooms")
                                .header(
                                        "X-Internal-Api-Key",
                                        internalApiKey
                                )
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "roomNumber": "999",
                                            "type": "SINGLE",
                                            "price": 50.0
                                        }
                                        """)
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownEndpointIsForbidden() throws Exception {

        mockMvc.perform(get("/api/unknown"))
                .andExpect(status().isForbidden());
    }
}