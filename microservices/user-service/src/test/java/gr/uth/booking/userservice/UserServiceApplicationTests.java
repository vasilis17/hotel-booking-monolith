
package gr.uth.booking.userservice;

import gr.uth.booking.userservice.model.User;
import gr.uth.booking.userservice.repository.UserRepository;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc(printOnlyOnFailure = true,
        print = org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint.NONE)
@Transactional
class UserServiceApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.internalApiKey}")
    private String internalApiKey;

    private User testUser;

    private String email;

    private final String password = "TestPassword123!";

    @BeforeEach
    void setUp() {

        email = UUID.randomUUID() + "@example.com";

        User user = new User();

        user.setName("Integration Test User");
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));

        testUser = userRepository.saveAndFlush(user);
    }

    @Test
    void contextLoads() {
    }

    @Test
    void shouldRegisterUser() throws Exception {

        String body = """
                {
                    "name": "New User",
                    "email": "%s",
                    "password": "TestPassword123!"
                }
                """.formatted(UUID.randomUUID() + "@example.com");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
    }

    @Test
    void shouldRejectDuplicateEmail() throws Exception {

        String body = """
                {
                    "name": "Duplicate User",
                    "email": "%s",
                    "password": "TestPassword123!"
                }
                """.formatted(email);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldLoginSuccessfully() throws Exception {

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    void shouldRejectInvalidPassword() throws Exception {

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("WrongPassword123!")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldFindUserByEmail() throws Exception {

        mockMvc.perform(get("/internal/users/by-email")
                        .param("email", email)
                        .header("X-Internal-Api-Key", internalApiKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(testUser.getId()))
                .andExpect(jsonPath("$.name").value("Integration Test User"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void shouldFindUserById() throws Exception {

        mockMvc.perform(get("/internal/users/{id}", testUser.getId())
                        .header("X-Internal-Api-Key", internalApiKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void shouldReturnNotFoundForUnknownUser() throws Exception {

        mockMvc.perform(get("/internal/users/{id}", Long.MAX_VALUE)
                        .header("X-Internal-Api-Key", internalApiKey))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectMissingApiKey() throws Exception {

        mockMvc.perform(get("/internal/users/{id}", testUser.getId()))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectInvalidApiKey() throws Exception {

        mockMvc.perform(get("/internal/users/{id}", testUser.getId())
                        .header("X-Internal-Api-Key", "invalid-key"))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectJwtWithoutInternalApiKey() throws Exception {

        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(password)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String token = JsonPath.read(response, "$.accessToken");

        mockMvc.perform(get("/internal/users/{id}", testUser.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    private String loginBody(String suppliedPassword) {

        return """
                {
                    "email": "%s",
                    "password": "%s"
                }
                """.formatted(email, suppliedPassword);
    }
}
