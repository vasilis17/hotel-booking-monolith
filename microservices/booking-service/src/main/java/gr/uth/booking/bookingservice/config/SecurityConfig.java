package gr.uth.booking.bookingservice.config;

import gr.uth.booking.bookingservice.jwt.JwtAuthenticationFilter;
import gr.uth.booking.bookingservice.jwt.JwtTokenProvider;
import gr.uth.booking.bookingservice.security.InternalApiKeyFilter;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtTokenProvider jwtTokenProvider;

    private final String internalApiKey;

    public SecurityConfig(
            JwtTokenProvider jwtTokenProvider,
            @Value("${app.internalApiKey}") String internalApiKey
    ) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.internalApiKey = internalApiKey;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http
    ) throws Exception {

        JwtAuthenticationFilter jwtFilter =
                new JwtAuthenticationFilter(jwtTokenProvider);

        InternalApiKeyFilter internalFilter =
                new InternalApiKeyFilter(internalApiKey);

        http
                .csrf(AbstractHttpConfigurer::disable)

                .formLogin(AbstractHttpConfigurer::disable)

                .httpBasic(AbstractHttpConfigurer::disable)

                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(
                                (request, response, authException) ->
                                        response.setStatus(
                                                HttpServletResponse.SC_FORBIDDEN
                                        )
                        )
                )

                .authorizeHttpRequests(auth -> auth

                        .dispatcherTypeMatchers(
                                DispatcherType.ERROR
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/reviews/room/*"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/internal/bookings/payment"
                        ).hasRole("INTERNAL_SERVICE")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/internal/bookings/*"
                        ).hasRole("INTERNAL_SERVICE")

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/bookings"
                        ).authenticated()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/bookings/user"
                        ).authenticated()

                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/bookings/*/status"
                        ).authenticated()

                        .requestMatchers(
                                HttpMethod.DELETE,
                                "/api/bookings/*"
                        ).authenticated()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/reviews"
                        ).authenticated()

                        .anyRequest().denyAll()
                )

                .addFilterBefore(
                        jwtFilter,
                        UsernamePasswordAuthenticationFilter.class
                )

                .addFilterBefore(
                        internalFilter,
                        JwtAuthenticationFilter.class
                );

        return http.build();
    }
}