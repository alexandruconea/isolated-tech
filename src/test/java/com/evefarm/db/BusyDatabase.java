package com.evefarm.db;

import com.evefarm.util.Threads;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

public final class BusyDatabase implements AutoCloseable {

    private static final int LONG_SECONDS = 20;

    private final CountDownLatch done = new CountDownLatch(1);
    private final Thread longSave;

    public BusyDatabase(Database database) throws InterruptedException {
        CountDownLatch started = new CountDownLatch(1);
        longSave = Threads.start("long-save", () -> database.transaction("Failed to keep the database busy",
                connection -> {
                    started.countDown();
                    try {
                        assertTrue(done.await(LONG_SECONDS, TimeUnit.SECONDS), "the long save was let go");
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }));
        assertTrue(started.await(LONG_SECONDS, TimeUnit.SECONDS), "a long save is running");
    }

    @Override
    public void close() throws InterruptedException {
        done.countDown();
        longSave.join();
    }
}
