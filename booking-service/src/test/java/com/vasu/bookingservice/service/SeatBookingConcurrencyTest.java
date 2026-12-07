package com.vasu.bookingservice.service;

import com.vasu.bookingservice.dto.request.BookingHoldRequest;
import com.vasu.bookingservice.entity.ShowSeat;
import com.vasu.bookingservice.enums.HoldStatus;
import com.vasu.bookingservice.enums.SeatStatus;
import com.vasu.bookingservice.exception.SeatUnavailableException;
import com.vasu.bookingservice.repository.SeatHoldRepository;
import com.vasu.bookingservice.repository.ShowSeatRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3308/booking_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD:root}",
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
class SeatBookingConcurrencyTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private ShowSeatRepository showSeatRepository;

    @Autowired
    private SeatHoldRepository seatHoldRepository;

    private final Queue<String> createdHoldReferences = new ConcurrentLinkedQueue<>();
    private ShowSeat testSeat;

    @AfterEach
    void cleanUp() {
        for (String holdReference : createdHoldReferences) {
            seatHoldRepository.findByHoldReferenceAndStatus(holdReference, HoldStatus.ACTIVE)
                    .ifPresent(seatHoldRepository::delete);
        }
        if (testSeat != null && showSeatRepository.existsById(testSeat.getId())) {
            showSeatRepository.delete(testSeat);
        }
    }

    @RepeatedTest(5)
    void twoUsersHoldSameSeat_onlyOneShouldSucceed() throws Exception {
        long showId = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        testSeat = showSeatRepository.saveAndFlush(ShowSeat.builder()
                .showId(showId)
                .screenSeatId(UUID.randomUUID().getLeastSignificantBits() & Long.MAX_VALUE)
                .price(new BigDecimal("100.00"))
                .status(SeatStatus.AVAILABLE)
                .build());
        long seatId = testSeat.getId();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Boolean> firstUser = pool.submit(() -> attemptHold(1L, showId, seatId, ready, start));
        Future<Boolean> secondUser = pool.submit(() -> attemptHold(2L, showId, seatId, ready, start));

        try {
            assertTrue(ready.await(5, TimeUnit.SECONDS), "Both callers should be ready before starting");
            start.countDown();

            boolean firstSucceeded = firstUser.get(10, TimeUnit.SECONDS);
            boolean secondSucceeded = secondUser.get(10, TimeUnit.SECONDS);
            assertNotEquals(firstSucceeded, secondSucceeded, "Exactly one caller should hold the seat");
        } finally {
            start.countDown();
            pool.shutdownNow();
            pool.awaitTermination(10, TimeUnit.SECONDS);
        }

        assertEquals(SeatStatus.HELD, showSeatRepository.findById(seatId).orElseThrow().getStatus());
        assertEquals(1, createdHoldReferences.size());
        String holdReference = createdHoldReferences.peek();
        assertTrue(seatHoldRepository.findByHoldReferenceAndStatus(holdReference, HoldStatus.ACTIVE).isPresent());
    }

    private boolean attemptHold(long userId, long showId, long seatId,
                                CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start the seat-hold race");
        }

        try {
            var response = bookingService.holdSeats(BookingHoldRequest.builder()
                    .showId(showId)
                    .seatIds(List.of(seatId))
                    .userId(userId)
                    .build());
            createdHoldReferences.add(response.getHoldReference());
            return true;
        } catch (SeatUnavailableException expected) {
            return false;
        }
    }
}