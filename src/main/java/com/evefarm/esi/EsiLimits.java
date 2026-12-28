package com.evefarm.esi;

import java.net.http.HttpHeaders;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;

final class EsiLimits {

    private static final Logger LOG = Logger.getLogger(EsiLimits.class.getName());
    private static final int FEW_ERRORS_LEFT = 5;
    private static final int DEFAULT_PAUSE_SECONDS = 5;
    private static final int LONGEST_PAUSE_SECONDS = 3_600;
    private static final int LONGEST_WAIT_SECONDS = 60;
    private static final int LONGEST_DELAY_MILLIS = 1_000;
    private static final int SECONDS_AFTER_NO_ANSWER = 2;
    private static final int ATTEMPTS = 3;
    private static final int FIRST_ERROR = 400;
    private static final int TOO_MANY_REQUESTS = 429;
    private static final String EVERYTHING = "";

    interface Sleeper {
        void sleep(Duration time) throws InterruptedException;
    }

    private final Clock clock;
    private final Sleeper sleeper;
    private final Map<String, Instant> closedUntil = new ConcurrentHashMap<>();
    private volatile boolean answering = true;

    EsiLimits() {
        this(Clock.systemUTC(), time -> Thread.sleep(notAllAtOnce(time)));
    }

    EsiLimits(Clock clock, Sleeper sleeper) {
        this.clock = clock;
        this.sleeper = sleeper;
    }

    static Duration notAllAtOnce(Duration time) {
        return time.plusMillis(ThreadLocalRandom.current().nextInt(LONGEST_DELAY_MILLIS));
    }

    void waitForTurn(String route) {
        for (Duration left = left(route); left.isPositive(); left = left(route)) {
            if (left.toSeconds() > LONGEST_WAIT_SECONDS) {
                throw new EsiException(TOO_MANY_REQUESTS, "too many requests; it can be asked again in "
                        + Math.ceilDiv(left.toSeconds(), 60) + " minutes");
            }
            rest(left);
        }
    }

    private Duration left(String route) {
        Instant now = clock.instant();
        Instant all = closedUntil.getOrDefault(EVERYTHING, now);
        Instant one = closedUntil.getOrDefault(route, now);
        return Duration.between(now, one.isAfter(all) ? one : all);
    }

    void heard(HttpResponse<?> response) {
        if (response.statusCode() < FIRST_ERROR) {
            answering = true;
        }
        int errorsLeft = number(response.headers(), "X-Esi-Error-Limit-Remain").orElse(FEW_ERRORS_LEFT);
        if (errorsLeft < FEW_ERRORS_LEFT) {
            number(response.headers(), "X-Esi-Error-Limit-Reset").filter(seconds -> seconds > 0).ifPresent(seconds ->
                    close(EVERYTHING, seconds, "ESI accepts only " + errorsLeft + " more errors"));
        }
    }

    boolean mayAskAgain(HttpResponse<?> response, String route, boolean repeatable, int attempt) {
        return switch (response.statusCode()) {
            case 420 -> {
                close(EVERYTHING, Math.max(1, number(response.headers(), "X-Esi-Error-Limit-Reset").orElse(1)),
                        "ESI's error limit is reached (420)");
                yield attempt < ATTEMPTS;
            }
            case TOO_MANY_REQUESTS -> {
                close(route, retryAfterSeconds(response.headers().firstValue("Retry-After")),
                        "ESI's rate limit is reached (429)");
                yield attempt < ATTEMPTS;
            }
            case 502, 503, 504 -> {
                int seconds = number(response.headers(), "Retry-After").orElse(SECONDS_AFTER_NO_ANSWER * attempt);
                boolean again = repeatable && answering && attempt < ATTEMPTS && seconds <= LONGEST_WAIT_SECONDS;
                if (again) {
                    rest(Duration.ofSeconds(seconds));
                } else {
                    answering = false;
                }
                yield again;
            }
            default -> false;
        };
    }

    private void close(String route, int seconds, String why) {
        Instant now = clock.instant();
        Instant until = now.plusSeconds(seconds);
        closedUntil.values().removeIf(at -> !at.isAfter(now));
        if (!closedUntil.containsKey(route)) {
            LOG.warning(why + "; asking " + (route.equals(EVERYTHING) ? "" : route + " ") + "again in " + seconds
                    + "s");
        }
        closedUntil.merge(route, until, (one, other) -> one.isAfter(other) ? one : other);
    }

    private void rest(Duration time) {
        try {
            sleeper.sleep(time);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for ESI", e);
        }
    }

    static int retryAfterSeconds(Optional<String> retryAfter) {
        return retryAfter.flatMap(EsiLimits::number)
                .map(seconds -> Math.clamp(seconds, 1, LONGEST_PAUSE_SECONDS)).orElse(DEFAULT_PAUSE_SECONDS);
    }

    static Optional<Integer> number(HttpHeaders headers, String header) {
        return headers.firstValue(header).flatMap(EsiLimits::number);
    }

    private static Optional<Integer> number(String text) {
        try {
            return Optional.of(Integer.valueOf(text.trim()));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
