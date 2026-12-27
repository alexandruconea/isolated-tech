package com.evefarm.ui.base;

import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.Component;
import java.awt.Window;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class BackgroundLoader {

    private static final Logger LOG = Logger.getLogger(BackgroundLoader.class.getName());
    private static final AtomicInteger OPENING = new AtomicInteger();

    public static <T> void loadToOpen(Component asker, String title, Supplier<T> query, Consumer<T> open,
                                      String what) {
        load(OPENING, query, loaded -> openFrom(asker, () -> open.accept(loaded)), what,
                failure -> openFrom(asker, () -> Dialogs.failed(asker, title, "read " + what, failure)));
    }

    private static void openFrom(Component asker, Runnable open) {
        SwingUtilities.invokeLater(() -> {
            if (!(asker instanceof Window window) || window.isDisplayable()) {
                open.run();
            }
        });
    }

    public static <T> void load(Supplier<T> query, Consumer<T> apply, String what, Consumer<Throwable> onFailure) {
        load(0, new AtomicInteger(), query, apply, what, onFailure);
    }

    public static <T> void load(AtomicInteger generation, Supplier<T> query, Consumer<T> apply, String what) {
        load(generation.incrementAndGet(), generation, query, apply, what, failure -> {
        });
    }

    public static <T> void load(AtomicInteger generation, Supplier<T> query, Consumer<T> apply, String what,
                                Consumer<Throwable> onFailure) {
        load(generation.incrementAndGet(), generation, query, apply, what, onFailure);
    }

    public static <T> void load(int current, AtomicInteger generation, Supplier<T> query, Consumer<T> apply,
                                String what) {
        load(current, generation, query, apply, what, failure -> {
        });
    }

    public static <T> void load(int current, AtomicInteger generation, Supplier<T> query, Consumer<T> apply,
                                String what, Consumer<Throwable> onFailure) {
        Future<?> savedBefore = BackgroundSaver.last();
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                savedBefore.get();
                return query.get();
            }

            @Override
            protected void done() {
                if (current != generation.get()) {
                    return;
                }
                try {
                    apply.accept(get());
                } catch (Exception e) {
                    Throwable cause = e instanceof ExecutionException && e.getCause() != null ? e.getCause() : e;
                    LOG.log(Level.WARNING, "Failed to load " + what, cause);
                    onFailure.accept(cause);
                }
            }
        }.execute();
    }

    private BackgroundLoader() {
    }
}
