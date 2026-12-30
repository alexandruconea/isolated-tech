package com.evefarm.pictures;

import com.evefarm.util.CsvTable;
import com.evefarm.util.Http;
import com.evefarm.util.Json;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;

public final class PublicFiles {

    static final String ESI = "esi.evetech.net";
    private static final Duration KEPT = Duration.ofDays(30);
    private static final String NAMES = ESI + "/universe/names/";
    private static final long FIRST_ID_OF_PLAYERS = 4_000_000;
    private static final int TRIES = 6;
    private static final int AT_ONCE = 6;
    private static final Http.Limits LIMITS = new Http.Limits(Duration.ofSeconds(30), Duration.ofMinutes(2), 128);
    private static final Pattern SHOWN_TO_EVERYONE = Pattern.compile(String.join("|",
            "www\\.fuzzwork\\.co\\.uk/dump/latest/csv/\\w+\\.csv",
            "images\\.evetech\\.net/(types/\\d+|corporations/(1000|500)\\d{3}|characters/3\\d{6})/\\w+\\?size=\\d+",
            "api\\.eve-scout\\.com/v2/public/signatures",
            "esi\\.evetech\\.net/(markets/prices|industry/systems|incursions|fw/systems|corporations/npccorps)/",
            "esi\\.evetech\\.net/sovereignty/systems",
            "esi\\.evetech\\.net/universe/(system_kills|system_jumps)/",
            "sde\\.evetech\\.net/tranquility/latest/\\w+(/\\d+\\.json|\\.jsonl)",
            "esi\\.evetech\\.net/loyalty/stores/1000\\d{3}/offers/",
            "esi\\.evetech\\.net/markets/10000002/(history|orders)/\\?[\\w&=]+"));

    private final Path folder;
    private final Semaphore turns = new Semaphore(AT_ONCE);
    private final Map<Path, Object> locks = new ConcurrentHashMap<>();

    public PublicFiles(Path folder) {
        this.folder = folder;
    }

    public CsvTable csv(String name) {
        return CsvTable.parse(text("www.fuzzwork.co.uk/dump/latest/csv/" + name));
    }

    public JsonNode json(String address) {
        return Json.tree(text(address), address);
    }

    public JsonNode attributes(int type) {
        return json("sde.evetech.net/tranquility/latest/typeDogma/" + type + ".json").path("dogmaAttributes");
    }

    static boolean isShownToEveryone(String address) {
        return SHOWN_TO_EVERYONE.matcher(address).matches();
    }

    private String text(String address) {
        return new String(get(address, null).orElseThrow(() -> new IllegalStateException(address + " isn't there")),
                StandardCharsets.UTF_8);
    }

    Optional<byte[]> get(String address, String compatibilityDate) {
        if (!isShownToEveryone(address)) {
            return Optional.empty();
        }
        return kept(address.replaceAll("\\W+", "_"), asking(address, compatibilityDate).GET().build());
    }

    Optional<byte[]> names(String ids, String compatibilityDate) {
        boolean ofPlayers = StreamSupport.stream(Json.tree(ids, "the numbers to name").spliterator(), false)
                .anyMatch(id -> id.asLong() >= FIRST_ID_OF_PLAYERS);
        if (ofPlayers) {
            return Optional.empty();
        }
        return kept("names_" + Integer.toHexString(ids.hashCode()), asking(NAMES, compatibilityDate)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(ids)).build());
    }

    private static HttpRequest.Builder asking(String address, String compatibilityDate) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("https://" + address))
                .header("User-Agent", "picture-maker").header("Accept-Encoding", "gzip");
        return compatibilityDate == null ? request : request.header("X-Compatibility-Date", compatibilityDate);
    }

    private Optional<byte[]> kept(String name, HttpRequest request) {
        Path file = folder.resolve(name);
        synchronized (locks.computeIfAbsent(file, ignored -> new Object())) {
            try {
                if (!isFresh(file)) {
                    Path fresh = Files.createDirectories(folder).resolve(name + ".part");
                    Files.write(fresh, ask(request));
                    Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
                }
                byte[] content = Files.readAllBytes(file);
                return content.length == 0 ? Optional.empty() : Optional.of(content);
            } catch (IOException e) {
                throw new IllegalStateException("Couldn't get " + request.uri(), e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Stopped while getting " + request.uri(), e);
            }
        }
    }

    static boolean isFresh(Path file) throws IOException {
        return Files.exists(file) && Files.getLastModifiedTime(file).toInstant().isAfter(Instant.now().minus(KEPT));
    }

    private byte[] ask(HttpRequest request) throws IOException, InterruptedException {
        for (int attempt = 1; ; attempt++) {
            turns.acquire();
            HttpResponse<Http.Body> answer;
            try {
                answer = Http.FOLLOWING_REDIRECTS.read(request, LIMITS);
            } finally {
                turns.release();
            }
            int status = answer.statusCode();
            if (status == 200) {
                return answer.body().bytes();
            }
            boolean busy = status == 429 || status == 420 || status >= 500;
            if (!busy) {
                return new byte[0];
            }
            if (attempt == TRIES) {
                throw new IOException(request.uri() + " answers with " + status);
            }
            Thread.sleep(Duration.ofSeconds(answer.headers().firstValueAsLong("Retry-After").orElse(1L << attempt)));
        }
    }
}
