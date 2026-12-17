package gr.uth.booking.bookingservice.client;

import gr.uth.booking.bookingservice.dto.RoomResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.NoSuchElementException;

@Component
public class RoomClient {

    private final RestClient restClient;

    public RoomClient(
            @Qualifier("roomRestClient") RestClient restClient
    ) {
        this.restClient = restClient;
    }

    public RoomResponse getRoomById(Long roomId) {

        try {
            RoomResponse room = restClient.get()
                    .uri("/internal/rooms/{id}", roomId)
                    .retrieve()
                    .body(RoomResponse.class);

            if (room == null) {
                throw new ServiceCommunicationException(
                        "Το Room Service επέστρεψε κενή απάντηση."
                );
            }

            return room;

        } catch (RestClientResponseException e) {

            if (e.getStatusCode().value() == 404) {
                throw new NoSuchElementException(
                        "Το δωμάτιο δεν βρέθηκε."
                );
            }

            throw new ServiceCommunicationException(
                    "Αποτυχία επικοινωνίας με το Room Service.",
                    e
            );

        } catch (RestClientException e) {

            throw new ServiceCommunicationException(
                    "Το Room Service δεν είναι διαθέσιμο.",
                    e
            );
        }
    }
}