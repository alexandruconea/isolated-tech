package com.evefarm.ui.base;

import com.evefarm.util.Threads;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class BackgroundSaver {

    private static final Logger LOG = Logger.getLogger(BackgroundSaver.class.getName());
    private static final int LONGEST_WAIT_SECONDS = 10;
    private static final ExecutorService SAVES = Threads.single("window-saves");
    private static volatile Future<?> last = CompletableFuture.completedFuture(null);

    public static void save(Component asker, String title, String what, Runnable work, Runnable then) {
        save(asker, title, what, work, then, () -> {
        });
    }

    public static void save(Component asker, String title, String what, Runnable work, Runnable then,
                            Runnable afterFailure) {
        save(() -> {
            work.run();
            return null;
        }, nothing -> then.run(), what, failure -> {
            afterFailure.run();
            Dialogs.failed(asker, title, what, failure);
        });
    }

    public static <T> void save(Supplier<T> work, Consumer<T> then, String what, Consumer<Throwable> onFailure) {
        last = SAVES.submit(() -> {
            T saved;
            try {
                saved = work.get();
            } catch (RuntimeException | Error e) {
                LOG.log(Level.WARNING, "Couldn't " + what, e);
                SwingUtilities.invokeLater(() -> onFailure.accept(e));
                return;
            }
            SwingUtilities.invokeLater(() -> then.accept(saved));
        });
    }

    static Future<?> last() {
        return last;
    }

    public static void finish() {
        try {
            last.get(LONGEST_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException | ExecutionException | TimeoutException e) {
            LOG.log(Level.WARNING, "The last change made in the window wasn't saved before closing", e);
        }
    }

    private BackgroundSaver() {
    }
}
