package gr.uth.booking.bookingservice.config;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.SQLException;
import java.util.Arrays;

public class TestDatabaseGuard implements
        ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String EXPECTED_URL =
            "jdbc:postgresql://localhost:5435/booking_test_db";

    private static final String EXPECTED_DATABASE =
            "booking_test_db";

    private static final String EXPECTED_USERNAME =
            "booking_service";

    @Override
    public void initialize(
            ConfigurableApplicationContext applicationContext
    ) {

        Environment environment =
                applicationContext.getEnvironment();

        boolean testProfileActive =
                Arrays.asList(environment.getActiveProfiles())
                        .contains("test");

        if (!testProfileActive) {
            throw new IllegalStateException(
                    "Integration tests require the test profile."
            );
        }

        String url = environment.getRequiredProperty(
                "spring.datasource.url"
        );

        String username = environment.getRequiredProperty(
                "spring.datasource.username"
        );

        String password = environment.getRequiredProperty(
                "spring.datasource.password"
        );

        if (!EXPECTED_URL.equals(url)) {
            throw new IllegalStateException(
                    "Unsafe database URL for integration tests."
            );
        }

        if (!EXPECTED_USERNAME.equals(username)) {
            throw new IllegalStateException(
                    "Unexpected database user for integration tests."
            );
        }

        try (
                Connection connection =
                        DriverManager.getConnection(
                                url,
                                username,
                                password
                        );

                Statement statement =
                        connection.createStatement();

                ResultSet resultSet =
                        statement.executeQuery(
                                "SELECT current_database(), current_user"
                        )
        ) {

            if (!resultSet.next()
                    || !EXPECTED_DATABASE.equals(resultSet.getString(1))
                    || !EXPECTED_USERNAME.equals(resultSet.getString(2))) {

                throw new IllegalStateException(
                        "Integration test database verification failed."
                );
            }

        } catch (SQLException exception) {

            throw new IllegalStateException(
                    "Cannot verify integration test database.",
                    exception
            );
        }
    }
}