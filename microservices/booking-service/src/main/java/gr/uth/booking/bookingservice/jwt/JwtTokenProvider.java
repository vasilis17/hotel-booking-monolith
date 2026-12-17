package gr.uth.booking.bookingservice.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.Key;

@Component
public class JwtTokenProvider {

    private final Key signingKey;

    public JwtTokenProvider(
            @Value("${app.jwtSecret}") String jwtSecret
    ) {
        this.signingKey = Keys.hmacShaKeyFor(
                Decoders.BASE64.decode(jwtSecret)
        );
    }

    public String validateAndGetEmail(String token) {

        Claims claims = Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();

        if (claims.getExpiration() == null) {
            throw new IllegalArgumentException(
                    "Το JWT δεν περιέχει ημερομηνία λήξης."
            );
        }

        String email = claims.getSubject();

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException(
                    "Το JWT δεν περιέχει έγκυρο χρήστη."
            );
        }

        return email;
    }
}