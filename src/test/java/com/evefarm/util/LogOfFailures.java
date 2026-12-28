package com.evefarm.util;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

public final class LogOfFailures implements BeforeEachCallback, AfterEachCallback {

    private static final Logger APP = Logger.getLogger("com.evefarm");
    private static final Kept KEPT = new Kept();

    static {
        APP.setUseParentHandlers(false);
        APP.addHandler(KEPT);
    }

    @Override
    public void beforeEach(ExtensionContext test) {
        KEPT.lines.clear();
    }

    @Override
    public void afterEach(ExtensionContext test) {
        if (test.getExecutionException().isPresent()) {
            System.err.print("The log of " + test.getUniqueId() + ":\n" + KEPT.text());
        }
        KEPT.lines.clear();
    }

    private static final class Kept extends Handler {

        private final Formatter formatter = new SimpleFormatter();
        private final Queue<LogRecord> lines = new ConcurrentLinkedQueue<>();

        @Override
        public void publish(LogRecord line) {
            line.getSourceMethodName();
            lines.add(line);
        }

        String text() {
            StringBuilder text = new StringBuilder();
            lines.forEach(line -> text.append(formatter.format(line)));
            return text.toString();
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }
}
