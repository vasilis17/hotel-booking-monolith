package gr.uth.booking.bookingservice.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class BookingLockRepository {

    private final JdbcTemplate jdbcTemplate;

    public BookingLockRepository(
            JdbcTemplate jdbcTemplate
    ) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockRoom(Long roomId) {

        if (roomId == null || roomId <= 0) {
            throw new IllegalArgumentException(
                    "Μη έγκυρο ID δωματίου."
            );
        }

        jdbcTemplate.query(
                "SELECT pg_advisory_xact_lock(?)",
                (ResultSetExtractor<Void>) resultSet -> null,
                roomId
        );
    }
}