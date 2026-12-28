package com.evefarm.pictures;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class EveAnswers {

    record Question(String host, String path, String query, String body, String compatibilityDate) {

        String address() {
            return host + path + parts().sorted().collect(Collectors.joining("&", query == null ? "" : "?", ""));
        }

        Map<String, String> values() {
            return parts().map(part -> part.split("=", 2)).collect(Collectors.toMap(part -> part[0], part -> part[1]));
        }

        private Stream<String> parts() {
            return query == null ? Stream.empty() : Arrays.stream(query.split("&"));
        }
    }

    record Answer(int status, String type, byte[] body) {

        static Answer json(int status, String text) {
            return new Answer(status, "application/json", text.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static final String HISTORY = "/markets/(\\d+)/history/";
    private static final String STRUCTURE = "/universe/structures/\\d+/";

    private final PublicFiles files;
    private final MarketPrices prices;
    private final Whereabouts whereabouts;
    private final Set<String> withoutAnswer = new ConcurrentSkipListSet<>();

    EveAnswers(PublicFiles files, MarketPrices prices) {
        this.files = files;
        this.prices = prices;
        this.whereabouts = new Whereabouts(files);
    }

    Set<String> withoutAnswer() {
        return withoutAnswer;
    }

    Answer to(Question question) {
        try {
            return answer(question).orElseGet(() -> {
                if (!PublicFiles.isShownToEveryone(question.address())) {
                    withoutAnswer.add(question.address());
                }
                return Answer.json(404, "{\"error\":\"Not here\"}");
            });
        } catch (IllegalStateException e) {
            withoutAnswer.add(question.address() + ": " + e.getMessage());
            return Answer.json(500, "{\"error\":\"Not now\"}");
        }
    }

    private Optional<Answer> answer(Question question) {
        Function<byte[], Answer> json = body -> new Answer(200, "application/json", body);
        return switch (question.host()) {
            case "images.evetech.net" -> MadeUpFaces.picture(question.path())
                    .or(() -> files.get(question.address(), null))
                    .map(picture -> new Answer(200, "image/png", picture));
            case "market.fuzzwork.co.uk" -> Optional.of(Answer.json(200, prices.offers(question.values())));
            case "api.github.com" -> Optional.of(Answer.json(404, "{\"message\":\"No newer version\"}"));
            case PublicFiles.ESI -> {
                if (question.path().matches(STRUCTURE)) {
                    yield Optional.of(Answer.json(403, "{\"error\":\"Forbidden\"}"));
                }
                if (question.path().matches(HISTORY)) {
                    long region = Long.parseLong(question.path().replaceAll(HISTORY, "$1"));
                    int type = Integer.parseInt(question.values().get("type_id"));
                    yield Optional.of(Answer.json(200, prices.history(region, type)));
                }
                yield question.path().equals("/universe/names/")
                        ? files.names(question.body(), question.compatibilityDate()).map(json)
                                .or(() -> Optional.of(Answer.json(200, "[]")))
                        : whereabouts.of(question.path()).map(where -> Answer.json(200, where))
                                .or(() -> files.get(question.address(), question.compatibilityDate()).map(json));
            }
            default -> files.get(question.address(), null).map(json);
        };
    }
}
