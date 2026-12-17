package gr.uth.booking.bookingservice.repository;

import gr.uth.booking.bookingservice.model.BookingOperation;
import gr.uth.booking.bookingservice.model.OperationStatus;
import gr.uth.booking.bookingservice.model.OperationType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BookingOperationRepository
        extends JpaRepository<BookingOperation, UUID> {

    Optional<BookingOperation> findFirstByBookingIdAndStatus(
            Long bookingId,
            OperationStatus status
    );

    Optional<BookingOperation> findFirstByBookingIdAndTypeAndStatus(
            Long bookingId,
            OperationType type,
            OperationStatus status
    );

    boolean existsByBookingIdAndStatus(
            Long bookingId,
            OperationStatus status
    );

    List<BookingOperation> findTop100ByStatusOrderByCreatedAtAsc(
            OperationStatus status
    );

    List<BookingOperation>
    findTop100ByStatusAndUpdatedAtBeforeOrderByUpdatedAtAscIdAsc(
            OperationStatus status,
            Instant cutoff
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT operation
            FROM BookingOperation operation
            WHERE operation.id = :id
            """)
    Optional<BookingOperation> findLockedById(
            @Param("id") UUID id
    );
}