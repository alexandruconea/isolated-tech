package com.evefarm.esi;

import com.evefarm.util.Http;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EsiHttpClientTest {

    private record Reply(int status, Map<String, String> headers, String body) {
    }

    private record Seen(String method, String path, String query, String compatibilityDate, String authorization,
                        String knownTag) {
    }

    private static final Reply NO_SUCH_PAGE =
            new Reply(404, Map.of(), "{\"error\":\"Requested page does not exist!\"}");

    private final Deque<Reply> replies = new ArrayDeque<>();
    private final Map<String, Deque<Reply>> pages = new HashMap<>();
    private final List<Seen> seen = Collections.synchronizedList(new ArrayList<>());
    private final List<Duration> waits = new ArrayList<>();
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-25T12:00:00Z"));
    private HttpServer server;
    private EsiHttpClient client;
    private final CountDownLatch testOver = new CountDownLatch(1);
    private final ExecutorService serverThreads = Executors.newCachedThreadPool();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(serverThreads);
        server.createContext("/", exchange -> {
            seen.add(new Seen(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                    exchange.getRequestURI().getQuery(), exchange.getRequestHeaders().getFirst("X-Compatibility-Date"),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("If-None-Match")));
            send(exchange, pages.getOrDefault(exchange.getRequestURI().getQuery(), replies).removeFirst());
        });
        server.start();
        client = client(Http.Limits.USUAL);
    }

    private static void send(HttpExchange exchange, Reply reply) throws IOException {
        reply.headers().forEach((name, value) -> exchange.getResponseHeaders().add(name, value));
        byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(reply.status(), bytes.length == 0 ? -1 : bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static Reply tagged(String tag, String body) {
        return new Reply(200, Map.of("ETag", tag, "Last-Modified", "Sat, 26 Dec 2026 18:00:00 GMT",
                "Expires", "Sat, 26 Dec 2026 19:00:00 GMT"), body);
    }

    private static Reply unchanged(String tag) {
        return new Reply(304, Map.of("ETag", tag, "Last-Modified", "Sat, 26 Dec 2026 19:00:00 GMT",
                "Expires", "Sat, 26 Dec 2026 20:00:00 GMT"), "");
    }

    private void onPage(int number, Reply... answers) {
        pages.put("page=" + number, new ArrayDeque<>(List.of(answers)));
    }

    private static Reply page(String body, int ofPages, String lastModified) {
        return new Reply(200, Map.of("X-Pages", String.valueOf(ofPages), "Last-Modified",
                "Fri, 09 Oct 2026 " + lastModified + " GMT"), body);
    }

    private EsiHttpClient client(Http.Limits answerLimits) {
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenAnswer(call -> now.get());
        return new EsiHttpClient("http://127.0.0.1:" + server.getAddress().getPort(), new EsiLimits(clock, wait -> {
            waits.add(wait);
            now.set(now.get().plus(wait));
        }), answerLimits);
    }

    @AfterEach
    void stopServer() {
        testOver.countDown();
        server.stop(0);
        serverThreads.shutdownNow();
    }

    @Test
    @Timeout(20)
    void anAnswerThatStopsHalfwayFailsInsteadOfWaitingForever() {
        server.createContext("/markets/prices/", exchange -> {
            exchange.sendResponseHeaders(200, 1_000);
            exchange.getResponseBody().write("[{\"type_id\":34,".getBytes(StandardCharsets.UTF_8));
            exchange.getResponseBody().flush();
            try {
                testOver.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> client(new Http.Limits(Duration.ofMillis(800), Duration.ofMinutes(1), 1))
                        .get("/markets/prices/", null, Map.of()));

        assertInstanceOf(HttpTimeoutException.class, error.getCause());
    }

    @Test
    void requestsCarryTheCompatibilityDateInsteadOfAVersionInThePath() {
        replies.add(new Reply(200, Map.of(), "{\"players\":1}"));

        String body = client.get("/status/", "token", Map.of("type_id", "34"));

        assertEquals("{\"players\":1}", body);
        assertEquals(new Seen("GET", "/status/", "type_id=34", EsiConfig.COMPATIBILITY_DATE, "Bearer token", null),
                seen.getFirst());
    }

    @Test
    void anAnswerThatHasNotChangedIsNotSentAgain() {
        replies.addAll(List.of(tagged("\"a\"", "[1]"), unchanged("\"a\""), tagged("\"b\"", "[2]"),
                unchanged("\"b\"")));

        List<String> read = Stream.generate(() -> client.get("/characters/1/orders/", "token", Map.of())).limit(4)
                .toList();

        assertEquals(List.of("[1]", "[1]", "[2]", "[2]"), read);
        assertEquals(Arrays.asList(null, "\"a\"", "\"a\"", "\"b\""), seen.stream().map(Seen::knownTag).toList());
    }

    @Test
    void answersWithTheSameTagAreNotMixedUp() {
        replies.addAll(List.of(tagged("\"a\"", "[34]"), tagged("\"a\"", "[35]"), unchanged("\"a\""),
                unchanged("\"a\"")));

        List<String> read = Stream.of("34", "35", "34", "35")
                .map(type -> client.get("/markets/10000002/orders/", null, Map.of("type_id", type))).toList();

        assertEquals(List.of("[34]", "[35]", "[34]", "[35]"), read);
    }

    @Test
    void whatEveRefreshesOnceADayIsAlwaysReadInFull() {
        Reply daily = new Reply(200, Map.of("ETag", "W/\"a\"", "Last-Modified", "Sat, 26 Dec 2026 11:03:11 GMT",
                "Expires", "Sun, 27 Dec 2026 11:05:00 GMT"), "[1]");
        replies.addAll(List.of(daily, daily));

        client.get("/markets/10000002/history/", null, Map.of("type_id", "34"));
        client.get("/markets/10000002/history/", null, Map.of("type_id", "34"));

        assertEquals(Arrays.asList(null, null), seen.stream().map(Seen::knownTag).toList());
    }

    @Test
    void whoeverMayNoLongerReadSomethingDoesNotGetWhatWasKept() {
        replies.add(tagged("\"a\"", "[1]"));
        replies.add(new Reply(403, Map.of(), "{\"error\":\"Character does not have required role(s)\"}"));
        client.get("/corporations/1/orders/", "director", Map.of());

        EsiException error = assertThrows(EsiException.class,
                () -> client.get("/corporations/1/orders/", "member", Map.of()));

        assertEquals(403, error.statusCode());
    }

    @Test
    void anUnchangedAnswerNobodyAskedAboutIsAFailure() {
        replies.add(unchanged("\"a\""));

        assertThrows(EsiException.class, () -> client.get("/characters/1/orders/", "token", Map.of()));
    }

    @Test
    void aDestinationIsSentInTheAddress() {
        replies.add(new Reply(204, Map.of(), ""));

        new AutopilotApi(client).addWaypoint(30_000_142L, true, "token");

        Seen request = seen.getFirst();
        assertEquals("POST /ui/autopilot/waypoint/", request.method() + " " + request.path());
        assertEquals(Set.of("destination_id=30000142", "clear_other_waypoints=true", "add_to_beginning=false"),
                Set.of(request.query().split("&")));
        assertEquals("Bearer token", request.authorization());
    }

    @Test
    void everyPageIsFetched() {
        onPage(1, page("[1]", 3, "10:00:00"));
        onPage(2, page("[2]", 3, "10:00:00"));
        onPage(3, page("[3]", 3, "10:00:00"));

        assertEquals(List.of("[1]", "[2]", "[3]"), client.getAllPages("/markets/10000002/orders/", null, Map.of()));
        assertEquals("page=1", seen.getFirst().query(), "the first page says how many there are");
        assertEquals(List.of("page=1", "page=2", "page=3"), seen.stream().map(Seen::query).sorted().toList());
    }

    @Test
    @Timeout(20)
    void pagesAreReadFiveAtATimeAndStayInOrder() {
        CyclicBarrier fiveTogether = new CyclicBarrier(5);
        AtomicInteger inside = new AtomicInteger();
        AtomicInteger most = new AtomicInteger();
        server.createContext("/characters/1/assets/", exchange -> {
            String page = exchange.getRequestURI().getQuery().replace("page=", "");
            if (!page.equals("1")) {
                most.accumulateAndGet(inside.incrementAndGet(), Math::max);
                try {
                    fiveTogether.await(5, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IOException("the pages aren't read five at a time", e);
                }
                inside.decrementAndGet();
            }
            send(exchange, page("[" + page + "]", 11, "10:00:00"));
        });

        assertEquals(IntStream.rangeClosed(1, 11).mapToObj(page -> "[" + page + "]").toList(),
                client.getAllPages("/characters/1/assets/", "token", Map.of()));
        assertEquals(5, most.get());
    }

    @Test
    void pagesFromTwoDifferentSnapshotsAreReadAgain() {
        onPage(1, page("[1a]", 2, "10:00:00"), page("[1b]", 2, "11:00:00"));
        onPage(2, page("[2b]", 2, "11:00:00"), page("[2b]", 2, "11:00:00"));

        assertEquals(List.of("[1b]", "[2b]"), client.getAllPages("/characters/1/assets/", "token", Map.of()));
        assertEquals(4, seen.size());
    }

    @Test
    void aListThatGotShorterWhileItWasReadIsReadAgain() {
        onPage(1, page("[1a]", 3, "10:00:00"), page("[1b]", 2, "11:00:00"));
        onPage(2, page("[2a]", 3, "10:00:00"), page("[2b]", 2, "11:00:00"));
        onPage(3, NO_SUCH_PAGE);

        assertEquals(List.of("[1b]", "[2b]"), client.getAllPages("/characters/1/assets/", "token", Map.of()));
    }

    @Test
    void aPageThatIsNeverThereIsAFailureAfterThreeReadings() {
        Reply first = page("[1]", 2, "10:00:00");
        onPage(1, first, first, first);
        onPage(2, NO_SUCH_PAGE, NO_SUCH_PAGE, NO_SUCH_PAGE);

        EsiException error = assertThrows(EsiException.class,
                () -> client.getAllPages("/characters/1/assets/", "token", Map.of()));

        assertEquals("ESI answered HTTP 404: Requested page does not exist!", error.getMessage());
        assertEquals(6, seen.size());
    }

    @Test
    void aListThatIsNotThereIsAskedForOnce() {
        onPage(1, NO_SUCH_PAGE);

        assertThrows(EsiException.class, () -> client.getAllPages("/characters/1/assets/", "token", Map.of()));

        assertEquals(1, seen.size());
    }

    @Test
    void aRateLimitedRequestIsRetriedAfterTheWaitEsiAsksFor() {
        replies.add(new Reply(429, Map.of("Retry-After", "7"), ""));
        replies.add(new Reply(200, Map.of(), "[]"));

        assertEquals("[]", client.get("/markets/prices/", null, Map.of()));
        assertEquals(List.of(Duration.ofSeconds(7)), waits);
        assertEquals(2, seen.size());
    }

    @Test
    void aRouteThatKeepsRefusingIsGivenUpAfterThreeTries() {
        for (int i = 0; i < 3; i++) {
            replies.add(new Reply(429, Map.of("Retry-After", "2"), "{\"error\":\"Too many requests\"}"));
        }

        EsiException error = assertThrows(EsiException.class, () -> client.get("/markets/prices/", null, Map.of()));

        assertEquals("ESI answered HTTP 429: Too many requests", error.getMessage());
        assertEquals(List.of(Duration.ofSeconds(2), Duration.ofSeconds(2)), waits);
    }

    @Test
    void aPauseOfManyMinutesIsReportedAtOnceAndNothingIsAskedUntilItIsOver() {
        replies.add(new Reply(429, Map.of("Retry-After", "700"), "{\"error\":\"Too many requests\"}"));

        EsiException error = assertThrows(EsiException.class,
                () -> client.get("/characters/1/wallet/", "token", Map.of()));
        now.set(now.get().plusSeconds(600));
        assertThrows(EsiException.class, () -> client.get("/characters/1/wallet/", "token", Map.of()));

        assertEquals("ESI answered HTTP 429: too many requests; it can be asked again in 12 minutes",
                error.getMessage());
        assertEquals(List.of(), waits, "nobody waits that long");
        assertEquals(1, seen.size());

        now.set(now.get().plusSeconds(60));
        replies.add(new Reply(200, Map.of(), "5.0"));
        assertEquals("5.0", client.get("/characters/1/wallet/", "token", Map.of()));
        assertEquals(List.of(Duration.ofSeconds(40)), waits, "the last minute is waited for");
    }

    @Test
    void theRequestsThatWaitedDoNotAllGoOutInTheSameMoment() {
        Set<Duration> pauses = Stream.generate(() -> EsiLimits.notAllAtOnce(Duration.ofSeconds(7))).limit(50)
                .collect(Collectors.toSet());

        assertTrue(pauses.size() > 1, pauses.toString());
        assertTrue(pauses.stream().allMatch(pause -> pause.toSeconds() == 7), pauses.toString());
    }

    @Test
    void onlyTheRouteThatIsLimitedHasToWait() {
        for (int i = 0; i < 3; i++) {
            replies.add(new Reply(429, Map.of("Retry-After", "30"), ""));
        }
        assertThrows(EsiException.class, () -> client.get("/characters/1/notifications/", "one", Map.of()));
        waits.clear();
        replies.add(new Reply(200, Map.of(), "[]"));
        replies.add(new Reply(200, Map.of(), "[]"));
        replies.add(new Reply(200, Map.of(), "[]"));

        client.get("/characters/1/wallet/", "one", Map.of());
        client.get("/characters/2/notifications/", "another", Map.of());
        assertEquals(List.of(), waits);
        client.get("/characters/1/notifications/", "one", Map.of());
        assertEquals(List.of(Duration.ofSeconds(30)), waits);
    }

    @Test
    void aServerThatDidntAnswerIsAskedTwiceMoreWithLongerPauses() {
        replies.add(new Reply(504, Map.of(), "<html><body>Gateway Timeout</body></html>"));
        replies.add(new Reply(502, Map.of(), ""));
        replies.add(new Reply(200, Map.of(), "[5]"));

        assertEquals("[5]", client.postJson("/universe/names/", null, List.of(5)));
        assertEquals(List.of(Duration.ofSeconds(2), Duration.ofSeconds(4)), waits);
    }

    @Test
    void aServerThatSaysWhenItIsBackIsAskedThenUnlessThatIsFarAway() {
        replies.add(new Reply(503, Map.of("Retry-After", "30"), ""));
        replies.add(new Reply(503, Map.of("Retry-After", "1200"), ""));

        assertThrows(EsiException.class, () -> client.get("/markets/prices/", null, Map.of()));

        assertEquals(List.of(Duration.ofSeconds(30)), waits);
        assertEquals(2, seen.size());
    }

    @Test
    void whileEveIsDownOnlyTheFirstRequestIsRepeated() {
        for (int i = 0; i < 5; i++) {
            replies.add(new Reply(503, Map.of(), "<html><body>Downtime</body></html>"));
        }

        assertEquals("ESI answered HTTP 503", assertThrows(EsiException.class,
                () -> client.get("/markets/prices/", null, Map.of())).getMessage());
        assertThrows(EsiException.class, () -> client.get("/markets/prices/", null, Map.of()));
        assertThrows(EsiException.class, () -> client.get("/markets/prices/", null, Map.of()));

        assertEquals(5, seen.size());
        assertEquals(2, waits.size());
    }

    @Test
    void aDestinationIsNeverSentTwice() {
        replies.add(new Reply(504, Map.of(), ""));

        assertThrows(EsiException.class,
                () -> new AutopilotApi(client).addWaypoint(30_000_142L, true, "token"));

        assertEquals(1, seen.size());
    }

    @Test
    void whoeverIsStoppedWhileWaitingDoesNotAskAgain() {
        replies.add(new Reply(429, Map.of(), ""));
        EsiHttpClient impatient = new EsiHttpClient("http://127.0.0.1:" + server.getAddress().getPort(),
                new EsiLimits(Clock.systemUTC(), wait -> {
                    throw new InterruptedException();
                }), Http.Limits.USUAL);

        assertThrows(IllegalStateException.class, () -> impatient.get("/markets/prices/", null, Map.of()));

        assertTrue(Thread.interrupted());
        assertEquals(1, seen.size());
    }

    @Test
    void packedAnswersAreUnpacked() throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(packed)) {
            out.write("[\"Amarr\"]".getBytes(StandardCharsets.UTF_8));
        }
        server.createContext("/universe/packed/", exchange -> {
            assertEquals("gzip", exchange.getRequestHeaders().getFirst("Accept-Encoding"));
            exchange.getResponseHeaders().add("Content-Encoding", "gzip");
            exchange.sendResponseHeaders(200, packed.size());
            try (OutputStream out = exchange.getResponseBody()) {
                packed.writeTo(out);
            }
        });

        assertEquals("[\"Amarr\"]", client.get("/universe/packed/", null, Map.of()));
    }

    @Test
    void whenTheErrorBudgetRunsLowTheNextRequestWaitsForTheReset() {
        replies.add(new Reply(200, Map.of("X-Esi-Error-Limit-Remain", "3", "X-Esi-Error-Limit-Reset", "9"), "[]"));
        replies.add(new Reply(200, Map.of("X-Esi-Error-Limit-Remain", "100", "X-Esi-Error-Limit-Reset", "60"), "[]"));
        replies.add(new Reply(200, Map.of("X-Esi-Error-Limit-Remain", "99", "X-Esi-Error-Limit-Reset", "60"), "[]"));

        client.get("/markets/prices/", null, Map.of());
        client.get("/markets/prices/", null, Map.of());

        assertEquals(List.of(Duration.ofSeconds(9)), waits);
        client.get("/markets/prices/", null, Map.of());
        assertEquals(1, waits.size(), "once the budget is full again nobody waits");
    }

    @Test
    void anErrorLimitWithoutAResetTimeStillWaitsBeforeRetrying() {
        replies.add(new Reply(420, Map.of("X-Esi-Error-Limit-Remain", "0", "X-Esi-Error-Limit-Reset", "0"), ""));
        replies.add(new Reply(200, Map.of(), "[]"));

        assertEquals("[]", client.get("/markets/prices/", null, Map.of()));
        assertEquals(List.of(Duration.ofSeconds(1)), waits);
    }

    @Test
    void unreadableNumberHeadersAreIgnored() {
        replies.add(new Reply(200, Map.of("X-Pages", "lots", "X-Esi-Error-Limit-Remain", "?"), "[1]"));

        assertEquals(List.of("[1]"), client.getAllPages("/markets/10000002/orders/", null, Map.of()));
        assertEquals(1, seen.size());
    }

    @Test
    void anErrorAnswerIsReportedWithItsStatus() {
        replies.add(new Reply(404, Map.of(), "{\"error\":\"Type not found\"}"));

        EsiException error = assertThrows(EsiException.class,
                () -> client.get("/universe/types/1/", null, Map.of()));

        assertEquals(404, error.statusCode());
        assertEquals("ESI answered HTTP 404: Type not found", error.getMessage());
    }

    @Test
    void retryAfterIsHonouredWithinSaneBounds() {
        assertEquals(12, EsiLimits.retryAfterSeconds(Optional.of("12")));
        assertEquals(900, EsiLimits.retryAfterSeconds(Optional.of("900")));
        assertEquals(5, EsiLimits.retryAfterSeconds(Optional.empty()), "no header -> default wait");
        assertEquals(5, EsiLimits.retryAfterSeconds(Optional.of("Wed, 21 Oct 2026 07:28:00 GMT")),
                "an HTTP-date isn't parsed -> default wait");
        assertEquals(3600, EsiLimits.retryAfterSeconds(Optional.of("86400")), "a day would be a mistake");
        assertEquals(1, EsiLimits.retryAfterSeconds(Optional.of("0")));
    }

    @Test
    void cacheTimesSayHowOldTheDataIsAndWhenEveHasNewData() {
        Instant served = Instant.parse("2026-10-12T15:18:22Z");

        EsiHttpClient.Cached cached = EsiHttpClient.cached("[]", served, Instant.parse("2026-10-12T14:22:08Z"),
                Instant.parse("2026-10-12T15:22:08Z"));

        assertEquals(Duration.ofSeconds(56 * 60 + 14), cached.age());
        assertEquals(Duration.ofSeconds(3 * 60 + 46), cached.freshFor());
        assertNull(EsiHttpClient.cached("[]", served, null, null).freshFor(), "unknown without the headers");
        assertEquals(Duration.ZERO, EsiHttpClient.cached("[]", served, null, null).age());
        assertEquals(Duration.ZERO, EsiHttpClient.cached("[]", served, served, served.minusSeconds(5)).freshFor());
    }

    private static String httpDate(Instant at) {
        return DateTimeFormatter.RFC_1123_DATE_TIME.format(at.atZone(ZoneOffset.UTC));
    }

    @Test
    void anAnswerIsAsOldAsEveSaysEvenWhenItHasNotChanged() {
        Instant now = Instant.now();
        replies.add(new Reply(200, Map.of("ETag", "\"a\"", "Last-Modified", httpDate(now.minus(Duration.ofMinutes(40))),
                "Expires", httpDate(now.plus(Duration.ofMinutes(20)))),
                "[{\"corporation_id\":1000043,\"loyalty_points\":500}]"));
        replies.add(new Reply(304, Map.of("ETag", "\"a\"", "Last-Modified", httpDate(now.minus(Duration.ofMinutes(10))),
                "Expires", httpDate(now.plus(Duration.ofMinutes(50)))), ""));

        EsiHttpClient.Cached first = client.getCached("/characters/42/loyalty/points/", "token", Map.of());
        EsiHttpClient.Cached cached = client.getCached("/characters/42/loyalty/points/", "token", Map.of());

        assertEquals(Duration.ofHours(1), first.age().plus(first.freshFor()));
        assertTrue(first.age().compareTo(Duration.ofMinutes(39)) > 0, first.age().toString());
        assertEquals("[{\"corporation_id\":1000043,\"loyalty_points\":500}]", cached.body());
        assertTrue(Math.abs(cached.age().minus(Duration.ofMinutes(10)).toSeconds()) <= 5, cached.age().toString());
        assertTrue(Math.abs(cached.freshFor().minus(Duration.ofMinutes(50)).toSeconds()) <= 5,
                cached.freshFor().toString());
    }

    @Test
    void responsesAreParsedPageByPageAndBadJsonNamesWhatFailed() {
        List<Integer> ids = client.readPages(List.of("[1, 2]", "[3]"), new TypeReference<List<Integer>>() {
        }, "ids");

        assertEquals(List.of(1, 2, 3), ids);
        assertEquals(5, client.read("{\"a\": 5}", JsonNode.class, "a node").path("a").asInt());
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> client.read("{oops", Integer.class, "market orders"));
        assertEquals("Failed to parse market orders", error.getMessage());
        assertEquals("Failed to parse ids", assertThrows(IllegalStateException.class,
                () -> client.readTree("[", "ids")).getMessage());
    }
}
