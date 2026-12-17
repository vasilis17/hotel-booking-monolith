package gr.uth.booking.bookingservice.client;

import gr.uth.booking.bookingservice.dto.UserResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.NoSuchElementException;

@Component
public class UserClient {

    private final RestClient restClient;

    public UserClient(
            @Qualifier("userRestClient") RestClient restClient
    ) {
        this.restClient = restClient;
    }

    public UserResponse getUserByEmail(String email) {

        try {
            UserResponse user = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/internal/users/by-email")
                            .queryParam("email", email)
                            .build())
                    .retrieve()
                    .body(UserResponse.class);

            if (user == null) {
                throw new ServiceCommunicationException(
                        "Το User Service επέστρεψε κενή απάντηση."
                );
            }

            return user;

        } catch (RestClientResponseException e) {

            if (e.getStatusCode().value() == 404) {
                throw new NoSuchElementException(
                        "Ο χρήστης δεν βρέθηκε."
                );
            }

            throw new ServiceCommunicationException(
                    "Αποτυχία επικοινωνίας με το User Service.",
                    e
            );

        } catch (RestClientException e) {

            throw new ServiceCommunicationException(
                    "Το User Service δεν είναι διαθέσιμο.",
                    e
            );
        }
    }

    public UserResponse getUserById(Long userId) {

        try {
            UserResponse user = restClient.get()
                    .uri("/internal/users/{id}", userId)
                    .retrieve()
                    .body(UserResponse.class);

            if (user == null) {
                throw new ServiceCommunicationException(
                        "Το User Service επέστρεψε κενή απάντηση."
                );
            }

            return user;

        } catch (RestClientResponseException e) {

            if (e.getStatusCode().value() == 404) {
                throw new NoSuchElementException(
                        "Ο χρήστης δεν βρέθηκε."
                );
            }

            throw new ServiceCommunicationException(
                    "Αποτυχία επικοινωνίας με το User Service.",
                    e
            );

        } catch (RestClientException e) {

            throw new ServiceCommunicationException(
                    "Το User Service δεν είναι διαθέσιμο.",
                    e
            );
        }
    }
}