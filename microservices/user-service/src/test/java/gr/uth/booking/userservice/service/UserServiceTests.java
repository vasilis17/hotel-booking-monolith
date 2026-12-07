
package gr.uth.booking.userservice.service;

import gr.uth.booking.userservice.dto.UserResponse;
import gr.uth.booking.userservice.model.User;
import gr.uth.booking.userservice.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTests {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    private User testUser;

    @BeforeEach
    void setUp() {

        testUser = new User();

        testUser.setId(1L);
        testUser.setName("Test User");
        testUser.setEmail("test@example.com");
        testUser.setPassword("encoded-password");
    }

    @Test
    void shouldRegisterUserSuccessfully() {

        when(userRepository.findByEmail("test@example.com"))
                .thenReturn(Optional.empty());

        when(passwordEncoder.encode("TestPassword123!"))
                .thenReturn("encoded-password");

        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> {
                    User user = invocation.getArgument(0);
                    user.setId(1L);
                    return user;
                });

        User result = userService.registerUser(
                "Test User",
                "test@example.com",
                "TestPassword123!"
        );

        assertNotNull(result);
        assertEquals(1L, result.getId());
        assertEquals("Test User", result.getName());
        assertEquals("test@example.com", result.getEmail());
        assertEquals("encoded-password", result.getPassword());

        verify(passwordEncoder).encode("TestPassword123!");
        verify(userRepository).save(any(User.class));
    }

    @Test
    void shouldRejectDuplicateEmail() {

        when(userRepository.findByEmail("test@example.com"))
                .thenReturn(Optional.of(testUser));

        assertThrows(RuntimeException.class, () ->
                userService.registerUser(
                        "Test User",
                        "test@example.com",
                        "TestPassword123!"
                )
        );

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void shouldRejectInvalidEmail() {

        assertThrows(RuntimeException.class, () ->
                userService.registerUser(
                        "Test User",
                        "invalid-email",
                        "TestPassword123!"
                )
        );

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void shouldRejectShortPassword() {

        assertThrows(RuntimeException.class, () ->
                userService.registerUser(
                        "Test User",
                        "test@example.com",
                        "123"
                )
        );

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void shouldFindUserByEmail() {

        when(userRepository.findByEmail("test@example.com"))
                .thenReturn(Optional.of(testUser));

        UserResponse result =
                userService.getUserByEmail("test@example.com");

        assertEquals(1L, result.getId());
        assertEquals("Test User", result.getName());
        assertEquals("test@example.com", result.getEmail());
    }

    @Test
    void shouldFindUserById() {

        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));

        UserResponse result =
                userService.getUserById(1L);

        assertEquals(1L, result.getId());
        assertEquals("Test User", result.getName());
        assertEquals("test@example.com", result.getEmail());
    }

    @Test
    void shouldRejectUnknownEmail() {

        when(userRepository.findByEmail("unknown@example.com"))
                .thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () ->
                userService.getUserByEmail("unknown@example.com")
        );
    }

    @Test
    void shouldRejectUnknownUserId() {

        when(userRepository.findById(999999L))
                .thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () ->
                userService.getUserById(999999L)
        );
    }
}
