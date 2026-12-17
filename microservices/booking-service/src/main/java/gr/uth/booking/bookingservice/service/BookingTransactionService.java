package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.repository.BookingLockRepository;
import gr.uth.booking.bookingservice.repository.BookingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class BookingTransactionService {

    private final BookingRepository bookingRepository;
    private final BookingLockRepository bookingLockRepository;

    public BookingTransactionService(
            BookingRepository bookingRepository,
            BookingLockRepository bookingLockRepository
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingLockRepository = bookingLockRepository;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking createBooking(
            Long userId,
            Long roomId,
            LocalDate checkIn,
            LocalDate checkOut,
            double totalPrice
    ) {

        bookingLockRepository.lockRoom(roomId);

        List<Booking> overlappingBookings =
                bookingRepository
                        .findByRoomIdAndStatusNotAndCheckoutDateAfterAndCheckInDateBefore(
                                roomId,
                                BookingStatus.CANCELLED,
                                checkIn,
                                checkOut
                        );

        if (!overlappingBookings.isEmpty()) {
            throw new IllegalArgumentException(
                    "Το δωμάτιο είναι ήδη κρατημένο για αυτές τις ημερομηνίες."
            );
        }

        Booking booking = new Booking();

        booking.setUserId(userId);
        booking.setRoomId(roomId);
        booking.setCheckInDate(checkIn);
        booking.setCheckoutDate(checkOut);
        booking.setTotalPrice(totalPrice);
        booking.setStatus(BookingStatus.PENDING);

        return bookingRepository.save(booking);
    }

    @Transactional(readOnly = true)
    public List<Booking> getBookingsByUserId(Long userId) {

        return bookingRepository.findByUserId(userId);
    }
}