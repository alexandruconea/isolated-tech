package com.evefarm.util;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

public final class LogLines extends Handler implements AutoCloseable {

    private final Logger log;
    private final boolean heardByOthers;
    private final List<String> lines = new CopyOnWriteArrayList<>();
    private final CountDownLatch first = new CountDownLatch(1);

    public LogLines(String source) {
        log = Logger.getLogger(source);
        heardByOthers = log.getUseParentHandlers();
        log.setUseParentHandlers(false);
        log.addHandler(this);
    }

    public List<String> all() {
        return List.copyOf(lines);
    }

    public boolean anyWithin(Duration time) throws InterruptedException {
        return first.await(time.toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public void publish(LogRecord line) {
        lines.add(line.getLevel() + ": " + line.getMessage());
        first.countDown();
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
        log.removeHandler(this);
        log.setUseParentHandlers(heardByOthers);
    }
}
