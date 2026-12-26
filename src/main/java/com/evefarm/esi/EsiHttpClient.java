package com.evefarm.esi;

import com.evefarm.util.Http;
import com.evefarm.util.Json;
import com.evefarm.util.Parallel;
import com.evefarm.util.WebService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.URLEncoder;
import java.net.http.HttpHeaders;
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
import java.util.stream.IntStream;

public final class EsiHttpClient {

    private static final Logger LOG = Logger.getLogger(EsiHttpClient.class.getName());
    private static final int PAGED_READ_ATTEMPTS = 3;
    private static final int PAGES_AT_ONCE = 5;
    private static final int NOT_MODIFIED = 304;
    private static final int NOT_FOUND = 404;
    private static final long MOST_BYTES_KEPT = 16 * 1024 * 1024;
    private static final Pattern NUMBERS = Pattern.compile("\\d+");

    public record Cached(String body, Duration age, Duration freshFor) {
    }

    private record Question(HttpRequest.Builder request, String route, boolean repeatable, Http.Body known) {
    }

    private record Answer(HttpHeaders headers, Http.Body body) {

        private String text() {
            return body.text();
        }
    }

    private final String baseUrl;
    private final EsiLimits limits;
    private final WebService esi;
    private final KeptAnswers kept = new KeptAnswers(MOST_BYTES_KEPT);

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
        return ask(path, accessTokenOrNull, query).text();
    }

    public Cached getCached(String path, String accessTokenOrNull, Map<String, String> query) {
        Answer answer = ask(path, accessTokenOrNull, query);
        return cached(answer.text(), httpDate(answer.headers().firstValue("Date")),
                httpDate(answer.headers().firstValue("Last-Modified")),
                httpDate(answer.headers().firstValue("Expires")));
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
        HttpRequest.Builder request = request(address(path, Map.of()), accessTokenOrNull)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.write(body), StandardCharsets.UTF_8));
        return answer(new Question(request, route(path, accessTokenOrNull), true, null)).text();
    }

    public void post(String path, String accessToken, Map<String, String> query) {
        answer(new Question(request(address(path, query), accessToken).POST(HttpRequest.BodyPublishers.noBody()),
                route(path, accessToken), false, null));
    }

    public List<String> getAllPages(String path, String accessTokenOrNull, Map<String, String> query) {
        for (int attempt = 1; ; attempt++) {
            boolean lastAttempt = attempt == PAGED_READ_ATTEMPTS;
            List<Answer> pages = new ArrayList<>();
            pages.add(page(1, path, accessTokenOrNull, query));
            int totalPages = EsiLimits.number(pages.getFirst().headers(), "X-Pages").orElse(1);
            try {
                pages.addAll(Parallel.map(IntStream.rangeClosed(2, totalPages).boxed().toList(), PAGES_AT_ONCE,
                        number -> page(number, path, accessTokenOrNull, query)));
                if (lastAttempt || areOneSnapshot(pages)) {
                    return pages.stream().map(Answer::text).toList();
                }
            } catch (EsiException e) {
                if (lastAttempt || e.statusCode() != NOT_FOUND) {
                    throw e;
                }
            }
            LOG.info("ESI refreshed " + path + " while its pages were being read; reading them again");
        }
    }

    private Answer page(int number, String path, String accessTokenOrNull, Map<String, String> query) {
        Map<String, String> pageQuery = new HashMap<>(query);
        pageQuery.put("page", String.valueOf(number));
        return ask(path, accessTokenOrNull, pageQuery);
    }

    private static boolean areOneSnapshot(List<Answer> pages) {
        return pages.stream().map(page -> page.headers().firstValue("Last-Modified")).distinct().count() == 1;
    }

    private Answer ask(String path, String accessTokenOrNull, Map<String, String> query) {
        String address = address(path, query);
        HttpRequest.Builder request = request(address, accessTokenOrNull).GET();
        KeptAnswers.Kept known = kept.at(address);
        if (known != null) {
            request.header("If-None-Match", known.tag());
        }
        Answer answer = answer(new Question(request, route(path, accessTokenOrNull), true,
                known == null ? null : known.body()));
        kept.keep(address, answer.headers(), answer.body());
        return answer;
    }

    private String address(String path, Map<String, String> query) {
        String queryString = query.entrySet().stream()
                .map(part -> encode(part.getKey()) + "=" + encode(part.getValue()))
                .collect(Collectors.joining("&"));
        return baseUrl + path + (queryString.isEmpty() ? "" : "?" + queryString);
    }

    private static HttpRequest.Builder request(String address, String accessTokenOrNull) {
        HttpRequest.Builder request = Http.request(address)
                .header("Accept", "application/json")
                .header("X-Compatibility-Date", EsiConfig.COMPATIBILITY_DATE);
        return accessTokenOrNull == null ? request : request.header("Authorization", "Bearer " + accessTokenOrNull);
    }

    private static String route(String path, String accessTokenOrNull) {
        return NUMBERS.matcher(path).replaceAll("#")
                + (accessTokenOrNull == null ? "" : " of " + Integer.toHexString(accessTokenOrNull.hashCode()));
    }

    private Answer answer(Question question) {
        for (int attempt = 1; ; attempt++) {
            limits.waitForTurn(question.route());
            HttpResponse<Http.Body> response = esi.ask(question.request());
            limits.heard(response);
            if (Http.isGood(response)) {
                return new Answer(response.headers(), response.body());
            }
            if (response.statusCode() == NOT_MODIFIED && question.known() != null) {
                return new Answer(response.headers(), question.known());
            }
            if (!limits.mayAskAgain(response, question.route(), question.repeatable(), attempt)) {
                throw new EsiException(response.statusCode(), response.body().text());
            }
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
