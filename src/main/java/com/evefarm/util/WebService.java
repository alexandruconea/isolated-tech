package com.evefarm.util;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public final class WebService {

    private final String name;
    private final Http http;
    private final Duration silenceLimit;

    public WebService(String name, Duration silenceLimit) {
        this(name, Http.DIRECT, silenceLimit);
    }

    public WebService(String name, Http http, Duration silenceLimit) {
        this.name = name;
        this.http = http;
        this.silenceLimit = silenceLimit;
    }

    public Http.Body get(String url) {
        return good(ask(Http.request(url).GET()));
    }

    public Http.Body post(HttpRequest.Builder request, String text) {
        return good(ask(request.POST(HttpRequest.BodyPublishers.ofString(text, StandardCharsets.UTF_8))));
    }

    public Http.Body good(HttpResponse<Http.Body> response) {
        if (!Http.isGood(response)) {
            throw new IllegalStateException(name + " answered HTTP " + response.statusCode()
                    + reason(response.body().text()));
        }
        return response.body();
    }

    public static String reason(String answer) {
        String error = Json.errorIn(answer);
        String text = Text.snippet(error.isBlank() ? answer : error);
        return text.isEmpty() || text.startsWith("<") ? "" : ": " + text;
    }

    public HttpResponse<Http.Body> ask(HttpRequest.Builder request) {
        try {
            return http.send(request.build(), Http.body(), silenceLimit);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to reach " + name, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for " + name, e);
        }
    }
}
