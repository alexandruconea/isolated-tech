package com.evefarm.util;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;

public final class Http {

    private static final Duration CONNECT_LIMIT = Duration.ofSeconds(10);
    private static final long CHECK_MILLIS = 200;

    public static final Http DIRECT = new Http(HttpClient.Redirect.NEVER);
    public static final Http FOLLOWING_REDIRECTS = new Http(HttpClient.Redirect.NORMAL);

    @FunctionalInterface
    public interface Received {
        void bytes(long soFar) throws IOException;
    }

    public record Limits(Duration silence, Duration total, int megabytes) {

        public static final Limits USUAL = new Limits(Duration.ofSeconds(20), Duration.ofMinutes(5), 32);

        int bytes() {
            return megabytes * 1024 * 1024;
        }
    }

    public record Body(byte[] sent, boolean packed, Limits limits) {

        public byte[] bytes() {
            if (!packed || sent.length == 0) {
                return sent;
            }
            try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(sent))) {
                byte[] unpacked = in.readNBytes(limits.bytes() + 1);
                if (unpacked.length > limits.bytes()) {
                    throw new IOException("It would be larger than " + limits.megabytes() + " MB");
                }
                return unpacked;
            } catch (IOException e) {
                throw new UncheckedIOException("The answer can't be unpacked", e);
            }
        }

        public String text() {
            return new String(bytes(), StandardCharsets.UTF_8);
        }
    }

    private final HttpClient.Redirect redirect;
    private final AtomicReference<HttpClient> client;

    private Http(HttpClient.Redirect redirect) {
        this.redirect = redirect;
        this.client = new AtomicReference<>(newClient(redirect));
    }

    private static HttpClient newClient(HttpClient.Redirect redirect) {
        return HttpClient.newBuilder().connectTimeout(CONNECT_LIMIT).followRedirects(redirect).build();
    }

    public static HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", AppInfo.userAgent())
                .header("Accept-Encoding", "gzip");
    }

    public static boolean isGood(HttpResponse<?> response) {
        return response.statusCode() / 100 == 2;
    }

    public HttpResponse<Body> read(HttpRequest request, Limits limits) throws IOException, InterruptedException {
        String host = request.uri().getHost();
        long started = System.nanoTime();
        return send(request, body(limits), limits.silence(), soFar -> {
            if (soFar > limits.bytes()) {
                throw new IOException("The answer of " + host + " is larger than " + limits.megabytes() + " MB");
            }
            if (System.nanoTime() - started >= limits.total().toNanos()) {
                throw new HttpTimeoutException("The answer of " + host + " wasn't complete after "
                        + limits.total().toSeconds() + " seconds");
            }
        });
    }

    private static HttpResponse.BodyHandler<Body> body(Limits limits) {
        return answer -> {
            boolean packed = answer.headers().firstValue("Content-Encoding").filter("gzip"::equalsIgnoreCase)
                    .isPresent();
            return HttpResponse.BodySubscribers.mapping(HttpResponse.BodySubscribers.limiting(
                    HttpResponse.BodySubscribers.ofByteArray(), limits.bytes()),
                    bytes -> new Body(bytes, packed, limits));
        };
    }

    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> body, Duration silence,
                                    Received received) throws IOException, InterruptedException {
        HttpClient current = client.get();
        Traffic traffic = new Traffic();
        CompletableFuture<HttpResponse<T>> exchange = current.sendAsync(request, answer -> {
            traffic.add(0);
            return new Counted<>(body.apply(answer), traffic);
        });
        try {
            while (true) {
                try {
                    HttpResponse<T> response = exchange.get(CHECK_MILLIS, TimeUnit.MILLISECONDS);
                    received.bytes(traffic.bytes());
                    return response;
                } catch (TimeoutException e) {
                    received.bytes(traffic.bytes());
                    if (traffic.silentFor(silence)) {
                        client.compareAndSet(current, newClient(redirect));
                        throw new HttpTimeoutException("Nothing came from " + request.uri().getHost() + " for "
                                + Math.max(1, silence.toSeconds()) + " seconds");
                    }
                }
            }
        } catch (ExecutionException e) {
            received.bytes(traffic.bytes());
            throw failure(e.getCause());
        } finally {
            exchange.cancel(true);
        }
    }

    private static IOException failure(Throwable cause) {
        return switch (cause) {
            case IOException io -> io;
            case RuntimeException unexpected -> throw unexpected;
            default -> new IOException(cause);
        };
    }

    private static final class Traffic {

        private final AtomicLong bytes = new AtomicLong();
        private volatile long lastAt = System.nanoTime();

        void add(long received) {
            bytes.addAndGet(received);
            lastAt = System.nanoTime();
        }

        long bytes() {
            return bytes.get();
        }

        boolean silentFor(Duration silence) {
            return System.nanoTime() - lastAt >= silence.toNanos();
        }
    }

    private record Counted<T>(HttpResponse.BodySubscriber<T> body, Traffic traffic)
            implements HttpResponse.BodySubscriber<T> {

        @Override
        public CompletionStage<T> getBody() {
            return body.getBody();
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            body.onSubscribe(subscription);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            traffic.add(buffers.stream().mapToLong(ByteBuffer::remaining).sum());
            body.onNext(buffers);
        }

        @Override
        public void onError(Throwable failure) {
            body.onError(failure);
        }

        @Override
        public void onComplete() {
            body.onComplete();
        }
    }
}
