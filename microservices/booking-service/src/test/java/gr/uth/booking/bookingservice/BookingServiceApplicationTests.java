package gr.uth.booking.bookingservice;

import gr.uth.booking.bookingservice.config.TestDatabaseGuard;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingServiceApplicationTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private Environment environment;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ==========================================
    // TEST 1 - APPLICATION CONTEXT
    // ==========================================

    @Test
    void contextLoads() {

        assertNotNull(applicationContext);
        assertNotNull(jdbcTemplate);
    }

    // ==========================================
    // TEST 2 - ACTIVE PROFILE
    // ==========================================

    @Test
    void activeProfile_ShouldBeTest() {

        assertTrue(
                Arrays.asList(environment.getActiveProfiles())
                        .contains("test")
        );
    }

    // ==========================================
    // TEST 3 - DATABASE NAME
    // ==========================================

    @Test
    void databaseConnection_ShouldUseTestDatabase() {

        String databaseName = jdbcTemplate.queryForObject(
                "SELECT current_database()",
                String.class
        );

        assertEquals(
                "booking_test_db",
                databaseName
        );
    }

    // ==========================================
    // TEST 4 - DATABASE USER
    // ==========================================

    @Test
    void databaseConnection_ShouldUseCorrectUser() {

        String databaseUser = jdbcTemplate.queryForObject(
                "SELECT current_user",
                String.class
        );

        assertEquals(
                "booking_service",
                databaseUser
        );
    }

    // ==========================================
    // TEST 5 - BOOKINGS TABLE
    // ==========================================

    @Test
    void databaseSchema_ShouldContainBookingsTable() {

        assertTrue(tableExists("bookings"));
    }

    // ==========================================
    // TEST 6 - REVIEWS TABLE
    // ==========================================

    @Test
    void databaseSchema_ShouldContainReviewsTable() {

        assertTrue(tableExists("reviews"));
    }

    // ==========================================
    // TEST 7 - BOOKING OPERATIONS TABLE
    // ==========================================

    @Test
    void databaseSchema_ShouldContainBookingOperationsTable() {

        assertTrue(tableExists("booking_operations"));
    }

    // ==========================================
    // TEST 8 - FOREIGN KEY CONSTRAINT
    // ==========================================

    @Test
    void databaseSchema_ShouldContainValidatedForeignKey() {

        Boolean exists = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM pg_constraint
                    WHERE conrelid =
                        'public.booking_operations'::regclass
                    AND conname =
                        'fk_booking_operation_booking'
                    AND contype = 'f'
                    AND convalidated = true
                    AND confrelid =
                        'public.bookings'::regclass
                    AND pg_get_constraintdef(oid) =
                        'FOREIGN KEY (booking_id) REFERENCES bookings(id)'
                )
                """,
                Boolean.class
        );

        assertEquals(Boolean.TRUE, exists);
    }

    // ==========================================
    // TEST 9 - PARTIAL UNIQUE INDEX
    // ==========================================

    @Test
    void databaseSchema_ShouldContainValidPartialUniqueIndex() {

        Boolean exists = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM pg_index i
                    JOIN pg_class c
                        ON c.oid = i.indexrelid
                    WHERE i.indrelid =
                        'public.booking_operations'::regclass
                    AND c.relname =
                        'uq_booking_pending_operation'
                    AND i.indisunique = true
                    AND i.indisvalid = true
                    AND i.indisready = true
                    AND i.indpred IS NOT NULL
                    AND i.indnatts = 1
                    AND pg_get_indexdef(i.indexrelid, 1, true)
                        = 'booking_id'
                    AND pg_get_expr(i.indpred, i.indrelid)
                        = '((status)::text = ''PENDING''::text)'
                )
                """,
                Boolean.class
        );

        assertEquals(Boolean.TRUE, exists);
    }

    // ==========================================
    // TEST 10 - RECOVERY CONFIGURATION
    // ==========================================

    @Test
    void recoveryScheduler_ShouldBeDisabled() {

        Boolean enabled = environment.getProperty(
                "app.recovery.enabled",
                Boolean.class
        );

        assertEquals(Boolean.FALSE, enabled);
    }

    // ==========================================
    // HELPER METHOD
    // ==========================================

    private boolean tableExists(String tableName) {

        Boolean exists = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.tables
                    WHERE table_schema = 'public'
                    AND table_name = ?
                    AND table_type = 'BASE TABLE'
                )
                """,
                Boolean.class,
                tableName
        );

        return Boolean.TRUE.equals(exists);
    }
}