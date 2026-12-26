package com.evefarm.util;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(20)
class HttpTest {

    private static final Duration PATIENCE = Duration.ofSeconds(15);
    private static final int MEGABYTE = 1024 * 1024;
    private static final Http.Limits USUAL = new Http.Limits(PATIENCE, PATIENCE, 1);

    private final CountDownLatch testOver = new CountDownLatch(1);
    private final ExecutorService serverThreads = Executors.newCachedThreadPool();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(serverThreads);
        server.start();
    }

    @AfterEach
    void stopServer() {
        testOver.countDown();
        server.stop(0);
        serverThreads.shutdownNow();
    }

    private HttpRequest serving(HttpHandler handler) {
        server.createContext("/", handler);
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/")).build();
    }

    private void stall() {
        try {
            testOver.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void write(HttpExchange exchange, String text) throws IOException {
        exchange.getResponseBody().write(text.getBytes(StandardCharsets.US_ASCII));
        exchange.getResponseBody().flush();
    }

    private static void answer(HttpExchange exchange, byte[] bytes) throws IOException {
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static byte[] packed(byte[] bytes) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(packed)) {
            out.write(bytes);
        }
        return packed.toByteArray();
    }

    private static HttpResponse<Http.Body> ask(HttpRequest request, Duration silence)
            throws IOException, InterruptedException {
        return Http.DIRECT.read(request, new Http.Limits(silence, PATIENCE, 1));
    }

    @Test
    void anAnswerThatStopsHalfwayIsGivenUp() {
        HttpRequest request = serving(exchange -> {
            exchange.sendResponseHeaders(200, 100);
            write(exchange, "[1, 2, ");
            stall();
        });

        HttpTimeoutException error = assertThrows(HttpTimeoutException.class,
                () -> ask(request, Duration.ofMillis(600)));

        assertTrue(error.getMessage().startsWith("Nothing came from 127.0.0.1"), error.getMessage());
    }

    @Test
    void aServerThatNeverAnswersIsGivenUp() {
        HttpRequest request = serving(exchange -> stall());

        assertThrows(HttpTimeoutException.class, () -> ask(request, Duration.ofMillis(600)));
    }

    @Test
    void aSlowAnswerIsReadToTheEndAsLongAsItKeepsComing() throws Exception {
        HttpRequest request = serving(exchange -> {
            exchange.sendResponseHeaders(200, 10);
            for (int i = 0; i < 10; i++) {
                write(exchange, String.valueOf(i));
                pause(150);
            }
            exchange.close();
        });

        assertEquals("0123456789", ask(request, Duration.ofMillis(1_200)).body().text(),
                "it takes 1.5 seconds, longer than the allowed silence");
    }

    @Test
    void aServerThatSendsALittleAtATimeIsGivenUpWhenTheTotalTimeIsOver() {
        HttpRequest request = serving(exchange -> {
            exchange.sendResponseHeaders(200, 0);
            while (testOver.getCount() > 0) {
                write(exchange, " ");
                pause(100);
            }
        });

        HttpTimeoutException error = assertThrows(HttpTimeoutException.class,
                () -> Http.DIRECT.read(request, new Http.Limits(PATIENCE, Duration.ofSeconds(1), 1)));

        assertEquals("The answer of 127.0.0.1 wasn't complete after 1 seconds", error.getMessage());
    }

    @Test
    void anAnswerLargerThanAllowedIsRefused() {
        HttpRequest request = serving(exchange -> answer(exchange, new byte[MEGABYTE + 1]));

        IOException error = assertThrows(IOException.class, () -> Http.DIRECT.read(request, USUAL));

        assertEquals("The answer of 127.0.0.1 is larger than 1 MB", error.getMessage());
    }

    @Test
    void aSmallAnswerThatUnpacksToMoreThanAllowedIsRefused() throws Exception {
        byte[] packed = packed(new byte[MEGABYTE + 1]);
        HttpRequest request = serving(exchange -> {
            exchange.getResponseHeaders().add("Content-Encoding", "gzip");
            answer(exchange, packed);
        });

        Http.Body answer = Http.DIRECT.read(request, USUAL).body();

        assertEquals("It would be larger than 1 MB",
                assertThrows(UncheckedIOException.class, answer::text).getCause().getMessage());
    }

    @Test
    void anAnswerAsLargeAsAllowedIsReadPackedOrNot() throws Exception {
        byte[] largest = new byte[MEGABYTE];
        byte[] packed = packed(largest);
        server.createContext("/packed", exchange -> {
            exchange.getResponseHeaders().add("Content-Encoding", "gzip");
            answer(exchange, packed);
        });
        HttpRequest request = serving(exchange -> answer(exchange, largest));

        assertArrayEquals(largest, Http.DIRECT.read(request, USUAL).body().bytes());
        assertArrayEquals(largest, Http.DIRECT.read(HttpRequest.newBuilder(request.uri().resolve("/packed")).build(),
                USUAL).body().bytes());
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void theBytesReceivedSoFarAreReportedAndTheLastReportHasThemAll() throws Exception {
        HttpRequest request = serving(exchange -> {
            exchange.sendResponseHeaders(200, 6);
            write(exchange, "abc");
            pause(450);
            write(exchange, "def");
            exchange.close();
        });
        List<Long> reported = new ArrayList<>();

        Http.DIRECT.send(request, HttpResponse.BodyHandlers.ofString(), PATIENCE, reported::add);

        assertTrue(reported.contains(3L), reported.toString());
        assertEquals(6L, reported.getLast());
    }

    @Test
    void whoeverFollowsTheBytesCanStopTheRequest() {
        HttpRequest request = serving(exchange -> stall());

        assertThrows(CancellationException.class, () -> Http.DIRECT.send(request,
                HttpResponse.BodyHandlers.ofString(), Duration.ofMinutes(5), soFar -> {
                    throw new CancellationException();
                }));
    }

    @Test
    void aRefusedConnectionIsStillAConnectException() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }

        assertThrows(ConnectException.class, () -> Http.DIRECT.read(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + closedPort + "/")).build(), USUAL));
    }

    @Test
    void redirectsAreFollowedOnlyWhereAskedFor() throws Exception {
        server.createContext("/moved", exchange -> {
            exchange.sendResponseHeaders(200, 3);
            write(exchange, "new");
            exchange.close();
        });
        HttpRequest request = serving(exchange -> {
            exchange.getResponseHeaders().add("Location", "/moved");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });

        assertEquals(302, Http.DIRECT.read(request, USUAL).statusCode());
        assertEquals("new", Http.FOLLOWING_REDIRECTS.read(request, USUAL).body().text());
    }
}
