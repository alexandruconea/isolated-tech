package com.evefarm.util;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

public final class WebService {

    private final String name;
    private final Http http;
    private final Http.Limits limits;

    public WebService(String name) {
        this(name, Http.Limits.USUAL);
    }

    public WebService(String name, Http.Limits limits) {
        this(name, Http.DIRECT, limits);
    }

    public WebService(String name, Http http, Http.Limits limits) {
        this.name = name;
        this.http = http;
        this.limits = limits;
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
            return http.read(request.build(), limits);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to reach " + name, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for " + name, e);
        }
    }
}
