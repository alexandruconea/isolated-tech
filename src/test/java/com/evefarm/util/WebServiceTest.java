package com.evefarm.util;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(20)
class WebServiceTest {

    private final AtomicReference<String> asked = new AtomicReference<>();
    private final WebService prices = new WebService("The price list",
            new Http.Limits(Duration.ofSeconds(15), Duration.ofSeconds(15), 1));
    private HttpServer server;
    private String url;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void answers(int status, String text) {
        server.createContext("/", exchange -> {
            asked.set(exchange.getRequestMethod() + " "
                    + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    private String failure() {
        return assertThrows(IllegalStateException.class, () -> prices.get(url)).getMessage();
    }

    @Test
    void aGoodAnswerIsGivenAsItCame() {
        answers(200, "Tritanium 4.5 ă");

        assertEquals("Tritanium 4.5 ă", prices.get(url).text());
        assertEquals("GET ", asked.get());
    }

    @Test
    void aTextIsSentAsItIs() {
        answers(201, "done");

        assertEquals("done", prices.post(Http.request(url), "34\n35 ă").text());
        assertEquals("POST 34\n35 ă", asked.get());
    }

    @Test
    void aRefusalNamesTheServiceAndItsReason() {
        answers(403, "{\"error\": \"The key is   not valid\"}");

        assertEquals("The price list answered HTTP 403: The key is not valid", failure());
    }

    @Test
    void aReasonThatIsNotInJsonIsShownToo() {
        answers(500, "Out of\norder");

        assertEquals("The price list answered HTTP 500: Out of order", failure());
    }

    @Test
    void aWebPageIsNotAReason() {
        answers(502, "<html><body>Bad gateway</body></html>");

        assertEquals("The price list answered HTTP 502", failure());
    }

    @Test
    void anEmptyRefusalShowsOnlyItsNumber() {
        answers(404, "");

        assertEquals("The price list answered HTTP 404", failure());
    }

    @Test
    void aServiceThatCannotBeReachedIsNamed() {
        server.stop(0);

        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> prices.get(url));

        assertEquals("Failed to reach The price list", failure.getMessage());
        assertInstanceOf(IOException.class, failure.getCause());
    }

    @Test
    void stoppingTheWorkStopsTheWaitForAnAnswer() {
        answers(200, "late");
        Thread.currentThread().interrupt();

        IllegalStateException failure = assertThrows(IllegalStateException.class, () -> prices.get(url));

        assertEquals("Interrupted while waiting for The price list", failure.getMessage());
        assertTrue(Thread.interrupted(), "the interruption is kept for the code that asked for it");
    }
}
