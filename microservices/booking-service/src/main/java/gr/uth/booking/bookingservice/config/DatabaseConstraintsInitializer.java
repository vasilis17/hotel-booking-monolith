package gr.uth.booking.bookingservice.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.DependsOn;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@DependsOn("entityManagerFactory")
public class DatabaseConstraintsInitializer
        implements ApplicationRunner {

    private static final Logger logger =
            LoggerFactory.getLogger(
                    DatabaseConstraintsInitializer.class
            );

    private final JdbcTemplate jdbcTemplate;

    public DatabaseConstraintsInitializer(
            JdbcTemplate jdbcTemplate
    ) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ==========================================
    // DATABASE INITIALIZATION
    // ==========================================

    @Override
    @Transactional
    public void run(ApplicationArguments args) {

        logger.info(
                "Initializing booking database constraints..."
        );

        acquireInitializationLock();

        createBookingOperationForeignKey();

        createPendingOperationUniqueIndex();

        logger.info(
                "Booking database constraints initialized successfully."
        );
    }

    // ==========================================
    // INITIALIZATION LOCK
    // ==========================================

    private void acquireInitializationLock() {

        jdbcTemplate.query(
                "SELECT pg_advisory_xact_lock(74201, 1)",
                (ResultSetExtractor<Void>) resultSet -> null
        );
    }

    // ==========================================
    // FOREIGN KEY
    // ==========================================

    private void createBookingOperationForeignKey() {

        jdbcTemplate.execute("""
                DO $$
                BEGIN
                    IF NOT EXISTS (
                        SELECT 1
                        FROM pg_constraint
                        WHERE conname = 'fk_booking_operation_booking'
                          AND conrelid =
                              'public.booking_operations'::regclass
                    ) THEN

                        ALTER TABLE public.booking_operations
                        ADD CONSTRAINT fk_booking_operation_booking
                        FOREIGN KEY (booking_id)
                        REFERENCES public.bookings(id);

                    END IF;
                END
                $$;
                """);

        logger.info(
                "Foreign key fk_booking_operation_booking ensured."
        );
    }

    // ==========================================
    // PARTIAL UNIQUE INDEX
    // ==========================================

    private void createPendingOperationUniqueIndex() {

        jdbcTemplate.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS
                    uq_booking_pending_operation
                ON public.booking_operations (booking_id)
                WHERE status = 'PENDING';
                """);

        logger.info(
                "Unique index uq_booking_pending_operation ensured."
        );
    }
}