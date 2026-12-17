package gr.uth.booking.bookingservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class RestClientConfig {

    @Value("${app.services.user.url}")
    private String userServiceUrl;

    @Value("${app.services.room.url}")
    private String roomServiceUrl;

    @Value("${app.services.payment.url}")
    private String paymentServiceUrl;

    @Value("${app.internalApiKey}")
    private String internalApiKey;

    @Bean("userRestClient")
    public RestClient userRestClient() {

        return createRestClient(userServiceUrl);
    }

    @Bean("roomRestClient")
    public RestClient roomRestClient() {

        return createRestClient(roomServiceUrl);
    }

    @Bean("paymentRestClient")
    public RestClient paymentRestClient() {

        return createRestClient(paymentServiceUrl);
    }

    private RestClient createRestClient(String baseUrl) {

        SimpleClientHttpRequestFactory factory =
                new SimpleClientHttpRequestFactory();

        factory.setConnectTimeout(2000);
        factory.setReadTimeout(5000);

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader(
                        "X-Internal-Api-Key",
                        internalApiKey
                )
                .build();
    }
}