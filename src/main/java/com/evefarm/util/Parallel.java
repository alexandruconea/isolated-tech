package com.evefarm.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.Function;

public final class Parallel {

    public static <T, R> List<R> map(Collection<T> items, int atOnce, Function<? super T, ? extends R> work) {
        if (items.isEmpty()) {
            return List.of();
        }
        try (ExecutorService workers = Executors.newFixedThreadPool(Math.min(atOnce, items.size()),
                Threads.named("parallel"))) {
            List<Future<R>> pending = new ArrayList<>(items.size());
            for (T item : items) {
                pending.add(workers.submit(() -> work.apply(item)));
            }
            try {
                List<R> results = new ArrayList<>(pending.size());
                for (Future<R> result : pending) {
                    results.add(result.get());
                }
                return results;
            } catch (ExecutionException e) {
                workers.shutdownNow();
                throw unchecked(e.getCause());
            } catch (InterruptedException e) {
                workers.shutdownNow();
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted before everything was done", e);
            }
        }
    }

    public static <T, R> Map<T, R> byItem(Collection<T> items, int atOnce, Function<? super T, ? extends R> work) {
        List<T> distinct = items.stream().distinct().toList();
        List<R> results = map(distinct, atOnce, work);
        Map<T, R> byItem = new LinkedHashMap<>();
        for (int i = 0; i < distinct.size(); i++) {
            byItem.put(distinct.get(i), results.get(i));
        }
        return byItem;
    }

    public static <T> void each(Collection<T> items, int atOnce, Consumer<? super T> work) {
        map(items, atOnce, item -> {
            work.accept(item);
            return null;
        });
    }

    private static RuntimeException unchecked(Throwable failure) {
        return switch (failure) {
            case RuntimeException unexpected -> unexpected;
            case Error error -> throw error;
            default -> new IllegalStateException(failure);
        };
    }

    private Parallel() {
    }
}
