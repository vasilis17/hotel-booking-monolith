package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.client.RoomClient;
import gr.uth.booking.bookingservice.client.UserClient;
import gr.uth.booking.bookingservice.dto.BookingRequest;
import gr.uth.booking.bookingservice.dto.BookingResponse;
import gr.uth.booking.bookingservice.dto.InternalBookingResponse;
import gr.uth.booking.bookingservice.dto.PaymentResponse;
import gr.uth.booking.bookingservice.dto.RoomResponse;
import gr.uth.booking.bookingservice.dto.UserResponse;
import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class BookingService {

    private final BookingTransactionService transactionService;

    private final BookingOperationTransactionService operationTransactionService;

    private final BookingOperationOrchestrator orchestrator;

    private final UserClient userClient;

    private final RoomClient roomClient;

    public BookingService(
            BookingTransactionService transactionService,
            BookingOperationTransactionService operationTransactionService,
            BookingOperationOrchestrator orchestrator,
            UserClient userClient,
            RoomClient roomClient
    ) {

        this.transactionService = transactionService;
        this.operationTransactionService = operationTransactionService;
        this.orchestrator = orchestrator;
        this.userClient = userClient;
        this.roomClient = roomClient;
    }

    // ==========================================
    // CREATE BOOKING
    // ==========================================

    public BookingResponse createBooking(
            BookingRequest request,
            String email
    ) {

        validateBookingRequest(request);

        UserResponse user =
                userClient.getUserByEmail(email);

        RoomResponse room =
                roomClient.getRoomById(request.getRoomId());

        if (!room.isAvailable()) {

            throw new IllegalArgumentException(
                    "Το δωμάτιο δεν είναι διαθέσιμο."
            );
        }

        if (!Double.isFinite(room.getPrice())
                || room.getPrice() <= 0) {

            throw new IllegalArgumentException(
                    "Μη έγκυρη τιμή δωματίου."
            );
        }

        long nights = ChronoUnit.DAYS.between(
                request.getCheckIn(),
                request.getCheckOut()
        );

        double totalPrice = nights * room.getPrice();

        if (!Double.isFinite(totalPrice)
                || totalPrice <= 0) {

            throw new IllegalArgumentException(
                    "Μη έγκυρο συνολικό ποσό κράτησης."
            );
        }

        Booking booking =
                transactionService.createBooking(
                        user.getId(),
                        room.getId(),
                        request.getCheckIn(),
                        request.getCheckOut(),
                        totalPrice
                );

        return toResponse(
                booking,
                user,
                room
        );
    }

    // ==========================================
    // GET USER BOOKINGS
    // ==========================================

    public List<BookingResponse> getUserBookings(
            String email
    ) {

        UserResponse user =
                userClient.getUserByEmail(email);

        List<Booking> bookings =
                transactionService.getBookingsByUserId(
                        user.getId()
                );

        Map<Long, RoomResponse> roomCache =
                new HashMap<>();

        return bookings.stream()
                .map(booking -> {

                    RoomResponse room =
                            roomCache.computeIfAbsent(
                                    booking.getRoomId(),
                                    roomClient::getRoomById
                            );

                    return toResponse(
                            booking,
                            user,
                            room
                    );
                })
                .toList();
    }

    // ==========================================
    // UPDATE BOOKING STATUS
    // ==========================================

    public BookingResponse updateBookingStatus(
            Long bookingId,
            BookingStatus newStatus,
            String email
    ) {

        if (newStatus == null) {

            throw new IllegalArgumentException(
                    "Η νέα κατάσταση είναι υποχρεωτική."
            );
        }

        if (newStatus == BookingStatus.CANCELLED) {

            return cancelBooking(
                    bookingId,
                    email
            );
        }

        if (newStatus == BookingStatus.CONFIRMED) {

            throw new IllegalArgumentException(
                    "Η επιβεβαίωση απαιτεί επιτυχή πληρωμή."
            );
        }

        UserResponse user =
                userClient.getUserByEmail(email);

        Booking existingBooking =
                operationTransactionService.getOwnedBooking(
                        bookingId,
                        user.getId()
                );

        RoomResponse room =
                roomClient.getRoomById(
                        existingBooking.getRoomId()
                );

        Booking booking =
                operationTransactionService.updateBookingStatus(
                        bookingId,
                        user.getId(),
                        newStatus
                );

        return toResponse(
                booking,
                user,
                room
        );
    }

    // ==========================================
    // CANCEL BOOKING
    // ==========================================

    public BookingResponse cancelBooking(
            Long bookingId,
            String email
    ) {

        UserResponse user =
                userClient.getUserByEmail(email);

        Booking existingBooking =
                operationTransactionService.getOwnedBooking(
                        bookingId,
                        user.getId()
                );

        RoomResponse room =
                roomClient.getRoomById(
                        existingBooking.getRoomId()
                );

        orchestrator.cancel(
                bookingId,
                user.getId()
        );

        Booking booking =
                operationTransactionService.getOwnedBooking(
                        bookingId,
                        user.getId()
                );

        return toResponse(
                booking,
                user,
                room
        );
    }

    // ==========================================
    // PROCESS PAYMENT
    // ==========================================

    public PaymentResponse processPayment(
            Long bookingId,
            String email
    ) {

        UserResponse user =
                userClient.getUserByEmail(email);

        return orchestrator.pay(
                bookingId,
                user.getId()
        );
    }

    // ==========================================
    // INTERNAL BOOKING INFORMATION
    // ==========================================

    public InternalBookingResponse getInternalBooking(
            Long bookingId,
            String email
    ) {

        UserResponse user =
                userClient.getUserByEmail(email);

        Booking booking =
                operationTransactionService.getOwnedBooking(
                        bookingId,
                        user.getId()
                );

        return new InternalBookingResponse(
                booking.getId(),
                booking.getUserId(),
                booking.getRoomId(),
                booking.getTotalPrice(),
                booking.getStatus()
        );
    }

    // ==========================================
    // REQUEST VALIDATION
    // ==========================================

    private void validateBookingRequest(
            BookingRequest request
    ) {

        if (request == null) {

            throw new IllegalArgumentException(
                    "Τα στοιχεία κράτησης είναι υποχρεωτικά."
            );
        }

        if (request.getRoomId() == null
                || request.getRoomId() <= 0) {

            throw new IllegalArgumentException(
                    "Μη έγκυρο room ID."
            );
        }

        if (request.getCheckIn() == null
                || request.getCheckOut() == null) {

            throw new IllegalArgumentException(
                    "Οι ημερομηνίες είναι υποχρεωτικές."
            );
        }

        if (!request.getCheckOut()
                .isAfter(request.getCheckIn())) {

            throw new IllegalArgumentException(
                    "Το check-out πρέπει να είναι μετά το check-in."
            );
        }

        if (request.getCheckIn()
                .isBefore(LocalDate.now())) {

            throw new IllegalArgumentException(
                    "Το check-in δεν μπορεί να είναι στο παρελθόν."
            );
        }

        long nights = ChronoUnit.DAYS.between(
                request.getCheckIn(),
                request.getCheckOut()
        );

        if (nights < 1 || nights > 30) {

            throw new IllegalArgumentException(
                    "Η κράτηση πρέπει να είναι από 1 έως 30 διανυκτερεύσεις."
            );
        }
    }

    // ==========================================
    // RESPONSE MAPPING
    // ==========================================

    private BookingResponse toResponse(
            Booking booking,
            UserResponse user,
            RoomResponse room
    ) {

        return new BookingResponse(
                booking.getId(),
                user,
                room,
                booking.getCheckInDate(),
                booking.getCheckoutDate(),
                booking.getTotalPrice(),
                booking.getStatus()
        );
    }
}