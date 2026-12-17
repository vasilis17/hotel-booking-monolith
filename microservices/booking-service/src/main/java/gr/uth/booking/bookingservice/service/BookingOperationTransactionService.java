package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingOperation;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.model.OperationStatus;
import gr.uth.booking.bookingservice.model.OperationType;
import gr.uth.booking.bookingservice.repository.BookingOperationRepository;
import gr.uth.booking.bookingservice.repository.BookingRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.NoSuchElementException;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

@Service
public class BookingOperationTransactionService {

    private final BookingRepository bookingRepository;
    private final BookingOperationRepository operationRepository;

    public BookingOperationTransactionService(
            BookingRepository bookingRepository,
            BookingOperationRepository operationRepository
    ) {
        this.bookingRepository = bookingRepository;
        this.operationRepository = operationRepository;
    }

    // ==========================================
    // PAYMENT PREPARATION
    // ==========================================

    @Transactional
    public BookingOperation preparePayment(
            Long bookingId,
            Long userId
    ) {

        Booking booking = findOwnedBooking(
                bookingId,
                userId
        );

        Optional<BookingOperation> existingOperation =
                operationRepository.findFirstByBookingIdAndStatus(
                        bookingId,
                        OperationStatus.PENDING
                );

        if (existingOperation.isPresent()) {

            BookingOperation operation =
                    existingOperation.get();

            if (operation.getType() == OperationType.PAYMENT) {
                return operation;
            }

            throw new IllegalArgumentException(
                    "Υπάρχει ήδη εκκρεμής ακύρωση."
            );
        }

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new IllegalArgumentException(
                    "Η κράτηση δεν είναι διαθέσιμη για πληρωμή."
            );
        }

        BigDecimal amount = toMoney(
                booking.getTotalPrice()
        );

        if (amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Μη έγκυρο ποσό πληρωμής."
            );
        }

        return createOperation(
                bookingId,
                OperationType.PAYMENT,
                amount
        );
    }

    // ==========================================
    // CANCELLATION PREPARATION
    // ==========================================

    @Transactional
    public BookingOperation prepareCancellation(
            Long bookingId,
            Long userId
    ) {

        Booking booking = findOwnedBooking(
                bookingId,
                userId
        );

        Optional<BookingOperation> existingOperation =
                operationRepository.findFirstByBookingIdAndStatus(
                        bookingId,
                        OperationStatus.PENDING
                );

        if (existingOperation.isPresent()) {

            BookingOperation operation =
                    existingOperation.get();

            if (operation.getType() == OperationType.CANCELLATION) {
                return operation;
            }

            throw new IllegalArgumentException(
                    "Υπάρχει εκκρεμής πληρωμή για την κράτηση."
            );
        }

        if (booking.getStatus() != BookingStatus.PENDING
                && booking.getStatus() != BookingStatus.CONFIRMED) {

            throw new IllegalArgumentException(
                    "Η κράτηση δεν μπορεί να ακυρωθεί."
            );
        }

        BigDecimal retainedAmount =
                calculateCancellationAmount(booking);

        BookingOperation operation = createOperation(
                bookingId,
                OperationType.CANCELLATION,
                retainedAmount
        );

        // No payment exists for a PENDING booking
        // without an active payment operation.

        if (booking.getStatus() == BookingStatus.PENDING) {

            booking.setTotalPrice(
                    retainedAmount.doubleValue()
            );

            booking.setStatus(BookingStatus.CANCELLED);

            operation.setStatus(OperationStatus.COMPLETED);

            bookingRepository.save(booking);

            return operationRepository.save(operation);
        }

        return operation;
    }

    // ==========================================
    // PAYMENT COMPLETION
    // ==========================================

    @Transactional
    public BookingOperation completePayment(
            Long bookingId,
            UUID operationId
    ) {

        Booking booking = findLockedBooking(bookingId);

        BookingOperation operation = findLockedOperation(
                operationId,
                bookingId,
                OperationType.PAYMENT
        );

        if (operation.getStatus() == OperationStatus.COMPLETED) {
            return operation;
        }

        validatePendingOperation(operation);

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new IllegalStateException(
                    "Μη έγκυρη κατάσταση κράτησης για επιβεβαίωση."
            );
        }

        booking.setStatus(BookingStatus.CONFIRMED);

        operation.setStatus(OperationStatus.COMPLETED);

        bookingRepository.save(booking);

        return operationRepository.save(operation);
    }

    // ==========================================
    // CANCELLATION COMPLETION
    // ==========================================

    @Transactional
    public BookingOperation completeCancellation(
            Long bookingId,
            UUID operationId
    ) {

        Booking booking = findLockedBooking(bookingId);

        BookingOperation operation = findLockedOperation(
                operationId,
                bookingId,
                OperationType.CANCELLATION
        );

        if (operation.getStatus() == OperationStatus.COMPLETED) {
            return operation;
        }

        validatePendingOperation(operation);

        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new IllegalStateException(
                    "Μη έγκυρη κατάσταση κράτησης για ακύρωση."
            );
        }

        booking.setTotalPrice(
                operation.getAmount().doubleValue()
        );

        booking.setStatus(BookingStatus.CANCELLED);

        operation.setStatus(OperationStatus.COMPLETED);

        bookingRepository.save(booking);

        return operationRepository.save(operation);
    }

    // ==========================================
    // DEFINITIVE OPERATION FAILURE
    // ==========================================

    @Transactional
    public BookingOperation failOperation(
            Long bookingId,
            UUID operationId
    ) {

        findLockedBooking(bookingId);

        BookingOperation operation =
                operationRepository.findLockedById(operationId)
                        .orElseThrow(() ->
                                new NoSuchElementException(
                                        "Η operation δεν βρέθηκε."
                                )
                        );

        if (!operation.getBookingId().equals(bookingId)) {
            throw new IllegalArgumentException(
                    "Η operation δεν αντιστοιχεί στην κράτηση."
            );
        }

        if (operation.getStatus() == OperationStatus.FAILED) {
            return operation;
        }

        validatePendingOperation(operation);

        operation.setStatus(OperationStatus.FAILED);

        return operationRepository.save(operation);
    }

// ==========================================
// RECOVERY
// ==========================================

    @Transactional(readOnly = true)
    public List<BookingOperation> getPendingOperations(
            Instant cutoff
    ) {

        return operationRepository
                .findTop100ByStatusAndUpdatedAtBeforeOrderByUpdatedAtAscIdAsc(
                        OperationStatus.PENDING,
                        cutoff
                );
    }

    @Transactional
    public Optional<BookingOperation> prepareRecoveryAttempt(
            Long bookingId,
            UUID operationId,
            Instant cutoff
    ) {

        findLockedBooking(bookingId);

        BookingOperation operation =
                operationRepository.findLockedById(operationId)
                        .orElseThrow(() ->
                                new NoSuchElementException(
                                        "Η operation δεν βρέθηκε."
                                )
                        );

        if (!operation.getBookingId().equals(bookingId)) {

            throw new IllegalArgumentException(
                    "Η operation δεν αντιστοιχεί στην κράτηση."
            );
        }

        if (operation.getStatus() != OperationStatus.PENDING) {

            return Optional.empty();
        }

        if (!operation.getUpdatedAt().isBefore(cutoff)) {

            return Optional.empty();
        }

        operation.setUpdatedAt(Instant.now());

        return Optional.of(
                operationRepository.save(operation)
        );
    }

    // ==========================================
    // PRIVATE HELPER METHODS
    // ==========================================

    private Booking findLockedBooking(Long bookingId) {

        if (bookingId == null || bookingId <= 0) {
            throw new IllegalArgumentException(
                    "Μη έγκυρο ID κράτησης."
            );
        }

        return bookingRepository.findLockedById(bookingId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Η κράτηση δεν βρέθηκε."
                        )
                );
    }

    private Booking findOwnedBooking(
            Long bookingId,
            Long userId
    ) {

        Booking booking = findLockedBooking(bookingId);

        if (!booking.getUserId().equals(userId)) {
            throw new AccessDeniedException(
                    "Δεν έχετε πρόσβαση σε αυτή την κράτηση."
            );
        }

        return booking;
    }

    private BookingOperation findLockedOperation(
            UUID operationId,
            Long bookingId,
            OperationType expectedType
    ) {

        BookingOperation operation =
                operationRepository.findLockedById(operationId)
                        .orElseThrow(() ->
                                new NoSuchElementException(
                                        "Η operation δεν βρέθηκε."
                                )
                        );

        if (!operation.getBookingId().equals(bookingId)) {
            throw new IllegalArgumentException(
                    "Η operation δεν αντιστοιχεί στην κράτηση."
            );
        }

        if (operation.getType() != expectedType) {
            throw new IllegalArgumentException(
                    "Μη έγκυρος τύπος operation."
            );
        }

        return operation;
    }

    private BookingOperation createOperation(
            Long bookingId,
            OperationType type,
            BigDecimal amount
    ) {

        BookingOperation operation = new BookingOperation();

        operation.setBookingId(bookingId);
        operation.setType(type);
        operation.setStatus(OperationStatus.PENDING);
        operation.setAmount(amount);

        return operationRepository.save(operation);
    }

    private void validatePendingOperation(
            BookingOperation operation
    ) {

        if (operation.getStatus() != OperationStatus.PENDING) {
            throw new IllegalStateException(
                    "Η operation δεν βρίσκεται σε εκκρεμή κατάσταση."
            );
        }
    }

    private BigDecimal calculateCancellationAmount(
            Booking booking
    ) {

        long hoursUntilCheckIn = ChronoUnit.HOURS.between(
                LocalDateTime.now(),
                booking.getCheckInDate().atStartOfDay()
        );

        if (hoursUntilCheckIn >= 48) {
            return BigDecimal.ZERO.setScale(2);
        }

        return toMoney(booking.getTotalPrice())
                .multiply(new BigDecimal("0.50"))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal toMoney(double amount) {

        if (!Double.isFinite(amount) || amount < 0) {
            throw new IllegalArgumentException(
                    "Μη έγκυρο χρηματικό ποσό."
            );
        }

        return BigDecimal.valueOf(amount)
                .setScale(2, RoundingMode.HALF_UP);
    }
// ==========================================
// UPDATE BOOKING STATUS
// ==========================================

    @Transactional
    public Booking updateBookingStatus(
            Long bookingId,
            Long userId,
            BookingStatus newStatus
    ) {

        if (newStatus == null) {

            throw new IllegalArgumentException(
                    "Η νέα κατάσταση είναι υποχρεωτική."
            );
        }

        Booking booking = findOwnedBooking(
                bookingId,
                userId
        );

        if (operationRepository.existsByBookingIdAndStatus(
                bookingId,
                OperationStatus.PENDING
        )) {

            throw new IllegalArgumentException(
                    "Υπάρχει εκκρεμής συναλλαγή για την κράτηση."
            );
        }

        BookingStatus currentStatus = booking.getStatus();

        boolean validTransition = switch (currentStatus) {

            case PENDING -> false;

            case CONFIRMED ->
                    newStatus == BookingStatus.CHECKED_IN;

            case CHECKED_IN ->
                    newStatus == BookingStatus.COMPLETED;

            case COMPLETED, CANCELLED -> false;
        };

        if (!validTransition) {

            throw new IllegalArgumentException(
                    "Μη επιτρεπτή αλλαγή κατάστασης από "
                            + currentStatus
                            + " σε "
                            + newStatus
            );
        }

        booking.setStatus(newStatus);

        return bookingRepository.save(booking);
    }

// ==========================================
// GET OWNED BOOKING
// ==========================================

    @Transactional(readOnly = true)
    public Booking getOwnedBooking(
            Long bookingId,
            Long userId
    ) {

        if (bookingId == null || bookingId <= 0) {

            throw new IllegalArgumentException(
                    "Μη έγκυρο booking ID."
            );
        }

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Η κράτηση δεν βρέθηκε."
                        )
                );

        if (!booking.getUserId().equals(userId)) {

            throw new AccessDeniedException(
                    "Δεν έχετε πρόσβαση σε αυτή την κράτηση."
            );
        }

        return booking;
    }
}