package com.evefarm.esi;

import com.evefarm.util.Http;
import com.evefarm.util.Json;
import com.evefarm.util.WebService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class EsiHttpClient {

    private static final Logger LOG = Logger.getLogger(EsiHttpClient.class.getName());
    private static final int PAGED_READ_ATTEMPTS = 3;
    private static final int NOT_FOUND = 404;
    private static final Pattern NUMBERS = Pattern.compile("\\d+");

    public record Cached(String body, Duration age, Duration freshFor) {
    }

    private record Question(HttpRequest.Builder request, String route, boolean repeatable) {
    }

    private final String baseUrl;
    private final EsiLimits limits;
    private final WebService esi;

    public EsiHttpClient() {
        this(EsiConfig.BASE_URL, new EsiLimits(), Http.Limits.USUAL);
    }

    EsiHttpClient(String baseUrl, EsiLimits limits, Http.Limits answerLimits) {
        this.baseUrl = baseUrl;
        this.limits = limits;
        this.esi = new WebService("ESI", answerLimits);
    }

    public <T> T read(String json, Class<T> type, String what) {
        return Json.read(json, type, what);
    }

    public <T> T read(String json, TypeReference<T> type, String what) {
        return Json.read(json, type, what);
    }

    public <T> List<T> readPages(List<String> pages, TypeReference<List<T>> type, String what) {
        return pages.stream().flatMap(page -> read(page, type, what).stream()).toList();
    }

    public JsonNode readTree(String json, String what) {
        return Json.tree(json, what);
    }

    public String get(String path, String accessTokenOrNull, Map<String, String> query) {
        return text(ask(path, accessTokenOrNull, query));
    }

    public Cached getCached(String path, String accessTokenOrNull, Map<String, String> query) {
        HttpResponse<Http.Body> response = ask(path, accessTokenOrNull, query);
        return cached(text(response), httpDate(response.headers().firstValue("Date")),
                httpDate(response.headers().firstValue("Last-Modified")),
                httpDate(response.headers().firstValue("Expires")));
    }

    static Cached cached(String body, Instant served, Instant lastModified, Instant expires) {
        Duration age = served == null || lastModified == null || lastModified.isAfter(served) ? Duration.ZERO
                : Duration.between(lastModified, served);
        Duration freshFor = served == null || expires == null ? null
                : expires.isAfter(served) ? Duration.between(served, expires) : Duration.ZERO;
        return new Cached(body, age, freshFor);
    }

    static Instant httpDate(Optional<String> header) {
        try {
            return header.map(value -> ZonedDateTime.parse(value.trim(), DateTimeFormatter.RFC_1123_DATE_TIME)
                    .toInstant()).orElse(null);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public String postJson(String path, String accessTokenOrNull, Object body) {
        HttpRequest.Builder request = request(path, accessTokenOrNull, Map.of())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8));
        return text(answer(new Question(request, route(path, accessTokenOrNull), true)));
    }

    public void post(String path, String accessToken, Map<String, String> query) {
        answer(new Question(request(path, accessToken, query).POST(HttpRequest.BodyPublishers.noBody()),
                route(path, accessToken), false));
    }

    public List<String> getAllPages(String path, String accessTokenOrNull, Map<String, String> query) {
        for (int attempt = 1; ; attempt++) {
            boolean lastAttempt = attempt == PAGED_READ_ATTEMPTS;
            List<HttpResponse<Http.Body>> pages = new ArrayList<>();
            pages.add(page(1, path, accessTokenOrNull, query));
            int totalPages = EsiLimits.number(pages.getFirst(), "X-Pages").orElse(1);
            try {
                for (int page = 2; page <= totalPages; page++) {
                    pages.add(page(page, path, accessTokenOrNull, query));
                }
                if (lastAttempt || areOneSnapshot(pages)) {
                    return pages.stream().map(EsiHttpClient::text).toList();
                }
            } catch (EsiException e) {
                if (lastAttempt || e.statusCode() != NOT_FOUND) {
                    throw e;
                }
            }
            LOG.info("ESI refreshed " + path + " while its pages were being read; reading them again");
        }
    }

    private HttpResponse<Http.Body> page(int number, String path, String accessTokenOrNull,
                                         Map<String, String> query) {
        Map<String, String> pageQuery = new HashMap<>(query);
        pageQuery.put("page", String.valueOf(number));
        return ask(path, accessTokenOrNull, pageQuery);
    }

    private static boolean areOneSnapshot(List<HttpResponse<Http.Body>> pages) {
        return pages.stream().map(page -> page.headers().firstValue("Last-Modified")).distinct().count() == 1;
    }

    private HttpResponse<Http.Body> ask(String path, String accessTokenOrNull, Map<String, String> query) {
        return answer(new Question(request(path, accessTokenOrNull, query).GET(), route(path, accessTokenOrNull),
                true));
    }

    private HttpRequest.Builder request(String path, String accessTokenOrNull, Map<String, String> query) {
        String queryString = query.entrySet().stream()
                .map(part -> encode(part.getKey()) + "=" + encode(part.getValue()))
                .collect(Collectors.joining("&"));
        HttpRequest.Builder request = Http.request(baseUrl + path + (queryString.isEmpty() ? "" : "?" + queryString))
                .header("Accept", "application/json")
                .header("X-Compatibility-Date", EsiConfig.COMPATIBILITY_DATE);
        return accessTokenOrNull == null ? request : request.header("Authorization", "Bearer " + accessTokenOrNull);
    }

    private static String route(String path, String accessTokenOrNull) {
        return NUMBERS.matcher(path).replaceAll("#")
                + (accessTokenOrNull == null ? "" : " of " + Integer.toHexString(accessTokenOrNull.hashCode()));
    }

    private HttpResponse<Http.Body> answer(Question question) {
        for (int attempt = 1; ; attempt++) {
            limits.waitForTurn(question.route());
            HttpResponse<Http.Body> response = esi.ask(question.request());
            limits.heard(response);
            if (Http.isGood(response)) {
                return response;
            }
            if (!limits.mayAskAgain(response, question.route(), question.repeatable(), attempt)) {
                throw new EsiException(response.statusCode(), text(response));
            }
        }
    }

    private static String text(HttpResponse<Http.Body> response) {
        return response.body().text();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
