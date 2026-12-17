package gr.uth.booking.bookingservice.repository;

import gr.uth.booking.bookingservice.model.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {

    List<Review> findByBookingRoomId(Long roomId);

    boolean existsByBookingId(Long bookingId);
}