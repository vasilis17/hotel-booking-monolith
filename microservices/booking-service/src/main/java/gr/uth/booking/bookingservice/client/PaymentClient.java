package gr.uth.booking.bookingservice.client;

import gr.uth.booking.bookingservice.dto.PaymentExecutionRequest;
import gr.uth.booking.bookingservice.dto.PaymentOperationResponse;
import gr.uth.booking.bookingservice.dto.RefundExecutionRequest;
import gr.uth.booking.bookingservice.model.OperationType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Component
public class PaymentClient {

    private final RestClient restClient;

    public PaymentClient(
            @Qualifier("paymentRestClient")
            RestClient restClient
    ) {
        this.restClient = restClient;
    }

    // ==========================================
    // EXECUTE PAYMENT
    // ==========================================

    public PaymentOperationResponse executePayment(
            PaymentExecutionRequest request
    ) {

        try {

            PaymentOperationResponse response =
                    restClient.post()
                            .uri("/internal/payments/execute")
                            .body(request)
                            .retrieve()
                            .body(PaymentOperationResponse.class);

            return validateResponse(
                    response,
                    request.getOperationId(),
                    request.getBookingId(),
                    OperationType.PAYMENT
            );

        } catch (RestClientException exception) {

            throw new ServiceCommunicationException(
                    "Αδυναμία επικοινωνίας με το Payment Service.",
                    exception
            );
        }
    }

    // ==========================================
    // EXECUTE REFUND
    // ==========================================

    public PaymentOperationResponse executeRefund(
            RefundExecutionRequest request
    ) {

        try {

            PaymentOperationResponse response =
                    restClient.post()
                            .uri("/internal/payments/refund")
                            .body(request)
                            .retrieve()
                            .body(PaymentOperationResponse.class);

            return validateResponse(
                    response,
                    request.getOperationId(),
                    request.getBookingId(),
                    OperationType.CANCELLATION
            );

        } catch (RestClientException exception) {

            throw new ServiceCommunicationException(
                    "Αδυναμία επικοινωνίας με το Payment Service.",
                    exception
            );
        }
    }

    // ==========================================
    // GET OPERATION RESULT
    // ==========================================

    public Optional<PaymentOperationResponse> getOperation(
            UUID operationId
    ) {

        try {

            PaymentOperationResponse response =
                    restClient.get()
                            .uri(
                                    "/internal/payments/operations/{operationId}",
                                    operationId
                            )
                            .retrieve()
                            .body(PaymentOperationResponse.class);

            if (response == null
                    || !Objects.equals(
                    operationId,
                    response.getOperationId()
            )
                    || response.getBookingId() == null
                    || response.getOperationType() == null
                    || response.getOperationStatus() == null) {

                throw new ServiceCommunicationException(
                        "Μη έγκυρη απάντηση από το Payment Service."
                );
            }

            return Optional.of(response);

        } catch (RestClientResponseException exception) {

            if (exception.getStatusCode().value() == 404) {

                return Optional.empty();
            }

            throw new ServiceCommunicationException(
                    "Αδυναμία ανάκτησης της payment operation.",
                    exception
            );

        } catch (RestClientException exception) {

            throw new ServiceCommunicationException(
                    "Αδυναμία επικοινωνίας με το Payment Service.",
                    exception
            );
        }
    }

    // ==========================================
    // RESPONSE VALIDATION
    // ==========================================

    private PaymentOperationResponse validateResponse(
            PaymentOperationResponse response,
            UUID expectedOperationId,
            Long expectedBookingId,
            OperationType expectedType
    ) {

        if (response == null) {

            throw new ServiceCommunicationException(
                    "Κενή απάντηση από το Payment Service."
            );
        }

        if (!Objects.equals(
                expectedOperationId,
                response.getOperationId()
        )) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρο operation ID στην απάντηση."
            );
        }

        if (!Objects.equals(
                expectedBookingId,
                response.getBookingId()
        )) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρο booking ID στην απάντηση."
            );
        }

        if (response.getOperationType() != expectedType) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρος τύπος payment operation."
            );
        }

        if (response.getOperationStatus() == null) {

            throw new ServiceCommunicationException(
                    "Μη έγκυρη κατάσταση payment operation."
            );
        }

        return response;
    }
}