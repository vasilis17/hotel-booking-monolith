
package gr.uth.booking.userservice.controller;

import gr.uth.booking.userservice.dto.RegisterRequest;
import gr.uth.booking.userservice.dto.LoginRequest;
import gr.uth.booking.userservice.dto.LoginResponse;
import gr.uth.booking.userservice.jwt.JwtTokenProvider;
import gr.uth.booking.userservice.model.User;
import gr.uth.booking.userservice.service.UserService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthController(
            UserService userService,
            AuthenticationManager authenticationManager,
            JwtTokenProvider jwtTokenProvider) {

        this.userService = userService;
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(
            @RequestBody RegisterRequest request) {

        try {

            User savedUser = userService.registerUser(
                    request.getName(),
                    request.getEmail(),
                    request.getPassword()
            );

            return new ResponseEntity<>(
                    "Ο χρήστης " + savedUser.getName() + " δημιουργήθηκε!",
                    HttpStatus.CREATED
            );

        } catch (DataIntegrityViolationException e) {

            return new ResponseEntity<>(
                    "Δεν ήταν δυνατή η εγγραφή του χρήστη",
                    HttpStatus.BAD_REQUEST
            );

        } catch (RuntimeException e) {

            String message = e.getMessage();

            if (!(e instanceof IllegalArgumentException) &&
                    !"Το email χρησιμοποιείται ήδη!".equals(message)) {
                throw e;
            }

            return new ResponseEntity<>(
                    message,
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody LoginRequest request) {

        try {

            Authentication authentication =
                    authenticationManager.authenticate(
                            new UsernamePasswordAuthenticationToken(
                                    request.getEmail(),
                                    request.getPassword()
                            )
                    );

            SecurityContextHolder.getContext()
                    .setAuthentication(authentication);

            String token =
                    jwtTokenProvider.generateToken(authentication);

            return new ResponseEntity<>(
                    new LoginResponse(token),
                    HttpStatus.OK
            );

        } catch (AuthenticationException e) {

            return new ResponseEntity<>(
                    "Λάθος email ή κωδικός!",
                    HttpStatus.UNAUTHORIZED
            );
        }
    }
}
