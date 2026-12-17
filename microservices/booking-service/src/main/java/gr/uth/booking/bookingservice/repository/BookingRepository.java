package gr.uth.booking.bookingservice.repository;

import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findLockedById(@Param("id") Long id);

    List<Booking> findByRoomIdAndStatusNotAndCheckoutDateAfterAndCheckInDateBefore(
            Long roomId,
            BookingStatus status,
            LocalDate checkInDate,
            LocalDate checkoutDate
    );
}