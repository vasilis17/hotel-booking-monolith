package gr.uth.booking.bookingservice.integration;

import gr.uth.booking.bookingservice.config.TestDatabaseGuard;
import gr.uth.booking.bookingservice.model.Booking;
import gr.uth.booking.bookingservice.model.BookingStatus;
import gr.uth.booking.bookingservice.model.BookingOperation;
import gr.uth.booking.bookingservice.model.OperationStatus;
import gr.uth.booking.bookingservice.repository.BookingRepository;
import gr.uth.booking.bookingservice.repository.BookingOperationRepository;
import gr.uth.booking.bookingservice.repository.ReviewRepository;
import gr.uth.booking.bookingservice.repository.BookingLockRepository;
import gr.uth.booking.bookingservice.service.BookingTransactionService;
import gr.uth.booking.bookingservice.service.BookingOperationTransactionService;
import gr.uth.booking.bookingservice.service.ReviewTransactionService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BookingConcurrencyIntegrationTests {

    @Autowired
    private BookingTransactionService bookingTransactionService;

    @Autowired
    private BookingOperationTransactionService operationTransactionService;

    @Autowired
    private ReviewTransactionService reviewTransactionService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private BookingOperationRepository operationRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private BookingLockRepository bookingLockRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final Long FIRST_USER_ID = 1L;
    private static final Long SECOND_USER_ID = 2L;

    private static final Long FIRST_ROOM_ID = 1L;
    private static final Long SECOND_ROOM_ID = 2L;

    private LocalDate checkIn;
    private LocalDate checkOut;

    // ==========================================
    // TEST SETUP
    // ==========================================

    @BeforeEach
    void setUp() {

        assertEquals(
                "booking_test_db",
                jdbcTemplate.queryForObject(
                        "SELECT current_database()",
                        String.class
                )
        );

        jdbcTemplate.update("DELETE FROM reviews");
        jdbcTemplate.update("DELETE FROM booking_operations");
        jdbcTemplate.update("DELETE FROM bookings");

        checkIn = LocalDate.now().plusDays(10);
        checkOut = checkIn.plusDays(3);
    }

    // ==========================================
    // TEST 1 - CONCURRENT DOUBLE BOOKING
    // ==========================================

    @Test
    void concurrentBookings_ForSameRoom_ShouldAllowOnlyOne()
            throws Exception {

        List<Boolean> results = runConcurrently(List.of(

                () -> attemptBooking(
                        FIRST_USER_ID,
                        FIRST_ROOM_ID,
                        checkIn,
                        checkOut
                ),

                () -> attemptBooking(
                        SECOND_USER_ID,
                        FIRST_ROOM_ID,
                        checkIn,
                        checkOut
                )
        ));

        assertEquals(1L, countSuccessful(results));
        assertEquals(1L, bookingRepository.count());
    }

    // ==========================================
    // TEST 2 - TEN CONCURRENT BOOKINGS
    // ==========================================

    @Test
    void concurrentBookings_WithTenUsers_ShouldAllowOnlyOne()
            throws Exception {

        List<Callable<Boolean>> tasks = new ArrayList<>();

        for (long i = 1; i <= 10; i++) {

            Long userId = i;

            tasks.add(() -> attemptBooking(
                    userId,
                    FIRST_ROOM_ID,
                    checkIn,
                    checkOut
            ));
        }

        List<Boolean> results = runConcurrently(tasks);

        assertEquals(1L, countSuccessful(results));
        assertEquals(9L, results.stream()
                .filter(result -> !result)
                .count());

        assertEquals(1L, bookingRepository.count());
    }

    // ==========================================
    // TEST 3 - DIFFERENT ROOMS
    // ==========================================

    @Test
    void concurrentBookings_ForDifferentRooms_ShouldBothSucceed()
            throws Exception {

        List<Boolean> results = runConcurrently(List.of(

                () -> attemptBooking(
                        FIRST_USER_ID,
                        FIRST_ROOM_ID,
                        checkIn,
                        checkOut
                ),

                () -> attemptBooking(
                        SECOND_USER_ID,
                        SECOND_ROOM_ID,
                        checkIn,
                        checkOut
                )
        ));

        assertEquals(2L, countSuccessful(results));
        assertEquals(2L, bookingRepository.count());
    }

    // ==========================================
    // TEST 4 - ADJACENT BOOKINGS
    // ==========================================

    @Test
    void concurrentBookings_WithAdjacentDates_ShouldBothSucceed()
            throws Exception {

        List<Boolean> results = runConcurrently(List.of(

                () -> attemptBooking(
                        FIRST_USER_ID,
                        FIRST_ROOM_ID,
                        checkIn,
                        checkOut
                ),

                () -> attemptBooking(
                        SECOND_USER_ID,
                        FIRST_ROOM_ID,
                        checkOut,
                        checkOut.plusDays(3)
                )
        ));

        assertEquals(2L, countSuccessful(results));
        assertEquals(2L, bookingRepository.count());
    }

    // ==========================================
    // TEST 5 - CONCURRENT PAYMENT PREPARATION
    // ==========================================

    @Test
    void concurrentPaymentPreparation_ShouldReuseOperation()
            throws Exception {

        Booking booking = createBooking(
                BookingStatus.PENDING
        );

        List<UUID> results = runConcurrently(List.of(

                () -> operationTransactionService
                        .preparePayment(
                                booking.getId(),
                                FIRST_USER_ID
                        ).getId(),

                () -> operationTransactionService
                        .preparePayment(
                                booking.getId(),
                                FIRST_USER_ID
                        ).getId()
        ));

        assertNotNull(results.get(0));

        assertEquals(
                results.get(0),
                results.get(1)
        );

        assertEquals(1L, operationRepository.count());

        BookingOperation operation =
                operationRepository.findById(results.get(0))
                        .orElseThrow();

        assertEquals(
                OperationStatus.PENDING,
                operation.getStatus()
        );
    }

    // ==========================================
    // TEST 6 - PAYMENT AND CANCELLATION
    // ==========================================

    @Test
    void concurrentPaymentAndCancellation_ShouldAllowOnlyOne()
            throws Exception {

        Booking booking = createBooking(
                BookingStatus.PENDING
        );

        List<Boolean> results = runConcurrently(List.of(

                () -> {

                    try {

                        operationTransactionService.preparePayment(
                                booking.getId(),
                                FIRST_USER_ID
                        );

                        return true;

                    } catch (IllegalArgumentException exception) {

                        return false;
                    }
                },

                () -> {

                    try {

                        operationTransactionService.prepareCancellation(
                                booking.getId(),
                                FIRST_USER_ID
                        );

                        return true;

                    } catch (IllegalArgumentException exception) {

                        return false;
                    }
                }
        ));

        assertEquals(1L, countSuccessful(results));
        assertEquals(1L, operationRepository.count());

        Booking savedBooking =
                bookingRepository.findById(booking.getId())
                        .orElseThrow();

        BookingOperation operation =
                operationRepository.findAll().get(0);

        if (results.get(0)) {

            assertEquals(
                    BookingStatus.PENDING,
                    savedBooking.getStatus()
            );

            assertEquals(
                    OperationStatus.PENDING,
                    operation.getStatus()
            );

        } else {

            assertEquals(
                    BookingStatus.CANCELLED,
                    savedBooking.getStatus()
            );

            assertEquals(
                    OperationStatus.COMPLETED,
                    operation.getStatus()
            );
        }
    }

    // ==========================================
    // TEST 7 - CONCURRENT DUPLICATE REVIEWS
    // ==========================================

    @Test
    void concurrentReviews_ForSameBooking_ShouldAllowOnlyOne()
            throws Exception {

        Booking booking = createBooking(
                BookingStatus.COMPLETED
        );

        List<Boolean> results = runConcurrently(List.of(

                () -> attemptReview(
                        booking.getId(),
                        "First review"
                ),

                () -> attemptReview(
                        booking.getId(),
                        "Second review"
                )
        ));

        assertEquals(1L, countSuccessful(results));
        assertEquals(1L, reviewRepository.count());
    }

    // ==========================================
    // TEST 8 - ADVISORY LOCK BLOCKING
    // ==========================================

    @Test
    void advisoryLock_ShouldBlockUntilFirstTransactionEnds()
            throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch firstLockAcquired =
                new CountDownLatch(1);

        CountDownLatch releaseFirstLock =
                new CountDownLatch(1);

        CountDownLatch secondAttemptStarted =
                new CountDownLatch(1);

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(transactionManager);

        try {

            Future<?> first = executor.submit(() -> {

                transactionTemplate.executeWithoutResult(status -> {

                    bookingLockRepository.lockRoom(FIRST_ROOM_ID);

                    firstLockAcquired.countDown();

                    awaitLatch(releaseFirstLock);
                });
            });

            assertTrue(
                    firstLockAcquired.await(
                            10,
                            TimeUnit.SECONDS
                    )
            );

            Future<?> second = executor.submit(() -> {

                transactionTemplate.executeWithoutResult(status -> {

                    secondAttemptStarted.countDown();

                    bookingLockRepository.lockRoom(FIRST_ROOM_ID);
                });
            });

            assertTrue(
                    secondAttemptStarted.await(
                            10,
                            TimeUnit.SECONDS
                    )
            );

            assertThrows(
                    TimeoutException.class,
                    () -> second.get(
                            500,
                            TimeUnit.MILLISECONDS
                    )
            );

            releaseFirstLock.countDown();

            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);

            assertTrue(first.isDone());
            assertTrue(second.isDone());

        } finally {

            releaseFirstLock.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            15,
                            TimeUnit.SECONDS
                    )
            );
        }
    }

    // ==========================================
    // HELPER - CONCURRENT EXECUTION
    // ==========================================

    private <T> List<T> runConcurrently(
            List<Callable<T>> tasks
    ) throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(tasks.size());

        CountDownLatch ready =
                new CountDownLatch(tasks.size());

        CountDownLatch start =
                new CountDownLatch(1);

        List<Future<T>> futures = new ArrayList<>();

        try {

            for (Callable<T> task : tasks) {

                futures.add(executor.submit(() -> {

                    ready.countDown();

                    if (!start.await(10, TimeUnit.SECONDS)) {

                        throw new IllegalStateException(
                                "Concurrent start timed out"
                        );
                    }

                    return task.call();
                }));
            }

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Not all threads became ready"
            );

            start.countDown();

            List<T> results = new ArrayList<>();

            for (Future<T> future : futures) {

                results.add(
                        future.get(30, TimeUnit.SECONDS)
                );
            }

            return results;

        } finally {

            start.countDown();

            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            15,
                            TimeUnit.SECONDS
                    )
            );
        }
    }

    // ==========================================
    // HELPER - ATTEMPT BOOKING
    // ==========================================

    private boolean attemptBooking(
            Long userId,
            Long roomId,
            LocalDate arrival,
            LocalDate departure
    ) {

        try {

            bookingTransactionService.createBooking(
                    userId,
                    roomId,
                    arrival,
                    departure,
                    150.0
            );

            return true;

        } catch (IllegalArgumentException exception) {

            return false;
        }
    }

    // ==========================================
    // HELPER - ATTEMPT REVIEW
    // ==========================================

    private boolean attemptReview(
            Long bookingId,
            String comment
    ) {

        try {

            reviewTransactionService.createReview(
                    bookingId,
                    FIRST_USER_ID,
                    5,
                    comment
            );

            return true;

        } catch (IllegalArgumentException exception) {

            return false;
        }
    }

    // ==========================================
    // HELPER - CREATE BOOKING
    // ==========================================

    private Booking createBooking(
            BookingStatus status
    ) {

        Booking booking = new Booking();

        booking.setUserId(FIRST_USER_ID);
        booking.setRoomId(FIRST_ROOM_ID);
        booking.setStatus(status);
        booking.setTotalPrice(150.0);

        if (status == BookingStatus.COMPLETED) {

            booking.setCheckInDate(
                    LocalDate.now().minusDays(6)
            );

            booking.setCheckoutDate(
                    LocalDate.now().minusDays(3)
            );

        } else {

            booking.setCheckInDate(checkIn);
            booking.setCheckoutDate(checkOut);
        }

        return bookingRepository.saveAndFlush(booking);
    }

    // ==========================================
    // HELPER - COUNT SUCCESSFUL RESULTS
    // ==========================================

    private long countSuccessful(
            List<Boolean> results
    ) {

        return results.stream()
                .filter(Boolean.TRUE::equals)
                .count();
    }

    // ==========================================
    // HELPER - WAIT FOR LATCH
    // ==========================================

    private void awaitLatch(CountDownLatch latch) {

        try {

            if (!latch.await(20, TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "Latch wait timed out"
                );
            }

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Thread interrupted",
                    exception
            );
        }
    }
}