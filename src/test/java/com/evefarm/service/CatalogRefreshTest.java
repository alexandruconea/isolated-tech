package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.util.Threads;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CatalogRefreshTest {

    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final String KEY = SettingsDao.STAR_MAP_IMPORTED_AT;

    private final Clock clock = mock(Clock.class);
    private final AtomicInteger downloads = new AtomicInteger();
    private SettingsDao settings;
    private CatalogRefresh refresh;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        now(NOW);
        refresh = new CatalogRefresh(settings, KEY, "the list", clock);
    }

    private void now(Instant time) {
        when(clock.instant()).thenReturn(time);
    }

    private void fail() {
        downloads.incrementAndGet();
        throw new IllegalStateException("offline");
    }

    @Test
    void whatWasDownloadedIsGoodForAMonth() {
        assertTrue(refresh.ifDue(() -> false, downloads::incrementAndGet));
        assertEquals(Optional.of(NOW.toString()), settings.get(KEY));

        now(NOW.plus(CatalogRefresh.MAX_AGE).minusSeconds(1));
        assertFalse(refresh.ifDue(() -> true, downloads::incrementAndGet));
        now(NOW.plus(CatalogRefresh.MAX_AGE));
        assertTrue(refresh.ifDue(() -> true, downloads::incrementAndGet));

        assertEquals(2, downloads.get());
    }

    @Test
    void aListThatWasLostIsDownloadedEvenIfItWasDownloadedToday() {
        refresh.ifDue(() -> false, downloads::incrementAndGet);

        assertTrue(refresh.ifDue(() -> false, downloads::incrementAndGet));
    }

    @Test
    void afterAFailureTheOldListIsUsedForAnHour() {
        Instant longAgo = NOW.minus(Duration.ofDays(40));
        settings.set(KEY, longAgo.toString());
        assertEquals(Optional.empty(), refresh.oldDataFrom());

        assertFalse(refresh.ifDue(() -> true, this::fail));
        assertFalse(refresh.ifDue(() -> true, this::fail));
        assertEquals(1, downloads.get());
        assertEquals(Optional.of(longAgo), refresh.oldDataFrom());

        now(NOW.plus(CatalogRefresh.RETRY_AFTER));
        assertTrue(refresh.ifDue(() -> true, downloads::incrementAndGet));
        assertEquals(Optional.empty(), refresh.oldDataFrom());
    }

    @Test
    void withoutAnyListTheFailureIsThrownAsItIsAndAnotherTryCanBeMadeAtOnce() {
        IllegalStateException failure = new IllegalStateException("offline");

        assertSame(failure, assertThrows(IllegalStateException.class, () -> refresh.ifDue(() -> false, () -> {
            throw failure;
        })));
        assertEquals(Optional.empty(), settings.get(KEY));
        assertTrue(refresh.ifDue(() -> false, downloads::incrementAndGet));
    }

    @Test
    void whoeverWaitedForADownloadThatFailedDoesNotStartAnother() throws InterruptedException {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch goOn = new CountDownLatch(1);
        AtomicReference<Throwable> first = new AtomicReference<>();
        AtomicReference<Throwable> second = new AtomicReference<>();
        Thread downloading = Threads.start("first", () -> first.set(assertThrows(IllegalStateException.class,
                () -> refresh.ifDue(() -> false, () -> {
                    started.countDown();
                    waitFor(goOn);
                    fail();
                }))));
        assertTrue(started.await(5, TimeUnit.SECONDS));
        Thread waiting = Threads.start("second", () -> second.set(assertThrows(IllegalStateException.class,
                () -> refresh.ifDue(() -> false, this::fail))));
        while (waiting.getState() != Thread.State.BLOCKED) {
            Thread.onSpinWait();
        }
        goOn.countDown();
        downloading.join();
        waiting.join();

        assertEquals(1, downloads.get());
        assertSame(first.get(), second.get());
    }

    private static void waitFor(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
