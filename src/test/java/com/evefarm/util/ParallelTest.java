package com.evefarm.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(20)
class ParallelTest {

    private static final List<Integer> NUMBERS = IntStream.rangeClosed(1, 40).boxed().toList();

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void theResultsKeepTheOrderOfTheItems() {
        List<Integer> doubled = Parallel.map(NUMBERS, 8, number -> {
            sleep(40 - number);
            return number * 2;
        });

        assertEquals(NUMBERS.stream().map(number -> number * 2).toList(), doubled);
        assertEquals(List.of(), Parallel.map(List.<Integer>of(), 8, number -> number));
    }

    @Test
    void noMoreThanAskedForRunAtOnce() {
        AtomicInteger running = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();

        Parallel.each(NUMBERS, 3, number -> {
            most.accumulateAndGet(running.incrementAndGet(), Math::max);
            sleep(3);
            running.decrementAndGet();
        });

        assertEquals(3, most.get());
        assertEquals(0, running.get());
    }

    @Test
    void theFirstFailureIsThrownAsItIsAndTheRestIsNotStarted() {
        IllegalStateException failure = new IllegalStateException("down");
        AtomicInteger started = new AtomicInteger();

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> Parallel.each(NUMBERS, 2, number -> {
            started.incrementAndGet();
            if (number == 1) {
                throw failure;
            }
            sleep(200);
        }));

        assertSame(failure, thrown);
        assertTrue(started.get() < NUMBERS.size(), started + " were started");
    }

    @Test
    void whoIsInterruptedStopsWaitingAndStaysInterrupted() throws InterruptedException {
        CountDownLatch working = new CountDownLatch(1);
        AtomicBoolean interrupted = new AtomicBoolean();
        AtomicBoolean failed = new AtomicBoolean();
        Thread waiting = Thread.ofPlatform().start(() -> {
            try {
                Parallel.each(NUMBERS, 2, number -> {
                    working.countDown();
                    sleep(10_000);
                });
            } catch (IllegalStateException e) {
                failed.set(true);
            }
            interrupted.set(Thread.currentThread().isInterrupted());
        });
        working.await();
        waiting.interrupt();
        waiting.join();

        assertTrue(failed.get());
        assertTrue(interrupted.get());
    }
}
