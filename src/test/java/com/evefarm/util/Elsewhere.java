package com.evefarm.util;

import javax.swing.SwingUtilities;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class Elsewhere {

    private static final int LONGEST_SECONDS = 30;

    public static <T> T inTheBackground(Callable<T> work) {
        FutureTask<T> task = new FutureTask<>(work);
        Threads.start("elsewhere", task);
        return resultOf(task);
    }

    public static <T> T inTheWindow(Callable<T> work) {
        FutureTask<T> task = new FutureTask<>(work);
        SwingUtilities.invokeLater(task);
        return resultOf(task);
    }

    public static void runInTheWindow(Runnable work) {
        inTheWindow(() -> {
            work.run();
            return null;
        });
    }

    private static <T> T resultOf(FutureTask<T> task) {
        try {
            return task.get(LONGEST_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException failure) {
                throw failure;
            }
            throw new AssertionError(e.getCause());
        } catch (TimeoutException | InterruptedException e) {
            throw new AssertionError("the work is still waiting", e);
        }
    }

    private Elsewhere() {
    }
}
