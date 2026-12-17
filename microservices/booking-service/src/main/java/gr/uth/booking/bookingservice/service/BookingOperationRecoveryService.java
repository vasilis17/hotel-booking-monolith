package gr.uth.booking.bookingservice.service;

import gr.uth.booking.bookingservice.client.ServiceCommunicationException;
import gr.uth.booking.bookingservice.model.BookingOperation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class BookingOperationRecoveryService {

    private static final Logger logger =
            LoggerFactory.getLogger(
                    BookingOperationRecoveryService.class
            );

    private final BookingOperationTransactionService transactionService;

    private final BookingOperationOrchestrator orchestrator;

    private final boolean recoveryEnabled;

    private final long minimumAgeMs;

    public BookingOperationRecoveryService(
            BookingOperationTransactionService transactionService,
            BookingOperationOrchestrator orchestrator,
            @Value("${app.recovery.enabled:false}")
            boolean recoveryEnabled,
            @Value("${app.recovery.minimum-age-ms:30000}")
            long minimumAgeMs
    ) {

        if (minimumAgeMs <= 0) {

            throw new IllegalArgumentException(
                    "Recovery minimum age must be positive."
            );
        }

        this.transactionService = transactionService;
        this.orchestrator = orchestrator;
        this.recoveryEnabled = recoveryEnabled;
        this.minimumAgeMs = minimumAgeMs;
    }

    // ==========================================
    // SCHEDULED RECOVERY
    // ==========================================

    @Scheduled(
            initialDelayString =
                    "${app.recovery.initial-delay-ms:30000}",
            fixedDelayString =
                    "${app.recovery.fixed-delay-ms:15000}"
    )
    public void recoverPendingOperations() {

        if (!recoveryEnabled) {
            return;
        }

        Instant cutoff = Instant.now()
                .minusMillis(minimumAgeMs);

        List<BookingOperation> operations =
                transactionService.getPendingOperations(
                        cutoff
                );

        if (operations.isEmpty()) {
            return;
        }

        logger.info(
                "Found {} pending booking operations for recovery.",
                operations.size()
        );

        int completed = 0;
        int deferred = 0;
        int skipped = 0;

        for (BookingOperation operation : operations) {

            try {

                Optional<BookingOperation> recoveryOperation =
                        transactionService.prepareRecoveryAttempt(
                                operation.getBookingId(),
                                operation.getId(),
                                cutoff
                        );

                if (recoveryOperation.isEmpty()) {

                    skipped++;

                    continue;
                }

                orchestrator.recoverOperation(
                        recoveryOperation.get()
                );

                completed++;

                logger.info(
                        "Recovered booking operation {} successfully.",
                        operation.getId()
                );

            } catch (ServiceCommunicationException exception) {

                deferred++;

                logger.warn(
                        "Recovery deferred for booking operation {}.",
                        operation.getId()
                );

            } catch (RuntimeException exception) {

                deferred++;

                logger.error(
                        "Unexpected recovery error for operation {}.",
                        operation.getId(),
                        exception
                );
            }
        }

        logger.info(
                "Recovery batch finished. Completed: {}, "
                        + "Deferred: {}, Skipped: {}",
                completed,
                deferred,
                skipped
        );
    }
}