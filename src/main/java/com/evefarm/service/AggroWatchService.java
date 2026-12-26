package com.evefarm.service;

import com.evefarm.db.dao.CharacterDao;
import com.evefarm.model.EveCharacter;
import com.evefarm.util.Threads;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class AggroWatchService {

    private static final Logger LOG = Logger.getLogger(AggroWatchService.class.getName());
    private static final long TAIL_MILLIS = 250;
    private static final Duration RESCAN_INTERVAL = Duration.ofSeconds(5);
    static final Duration QUIET_TIME = Duration.ofSeconds(15);
    static final Duration THREAT_QUIET_TIME = Duration.ofSeconds(60);
    static final Duration DECLOAK_QUIET_TIME = Duration.ofSeconds(10);

    public record Alert(String characterName, String attacker, Instant at) {
    }

    public interface Listener {
        void onAggro(Alert alert);
    }

    public enum Kind {
        PLAYER_ATTACK, NPC_ATTACK, DECLOAK
    }

    public record Threat(String characterName, Kind kind, String source) {
    }

    private record TailedLog(long characterId, LogTail tail) {
    }

    private final Supplier<Path> directory;
    private final Supplier<Map<Long, String>> characters;
    private final Clock clock;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<Threat>> threatListeners = new CopyOnWriteArrayList<>();
    private final Map<Long, TailedLog> logs = new HashMap<>();
    private final Map<Long, Instant> lastHostile = new HashMap<>();
    private final Map<Kind, Map<Long, Instant>> lastThreat = new EnumMap<>(Kind.class);
    private final Set<String> users = new HashSet<>();
    private Map<Long, String> names = Map.of();
    private ScheduledExecutorService executor;
    private ScheduledFuture<?> task;
    private Instant lastScan;
    private boolean firstScan;

    public AggroWatchService(KillService killService, CharacterDao characterDao) {
        this(killService::gameLogDirectory, () -> {
            Map<Long, String> names = new HashMap<>();
            for (EveCharacter character : characterDao.listAll()) {
                names.put(character.characterId(), character.characterName());
            }
            return names;
        }, Clock.systemUTC());
    }

    AggroWatchService(Supplier<Path> directory, Supplier<Map<Long, String>> characters, Clock clock) {
        this.directory = directory;
        this.characters = characters;
        this.clock = clock;
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void addThreatListener(Consumer<Threat> listener) {
        threatListeners.add(listener);
    }

    public synchronized void want(String user, boolean wanted) {
        if (wanted) {
            users.add(user);
        } else {
            users.remove(user);
        }
        if (users.isEmpty()) {
            stop();
        } else {
            start();
        }
    }

    synchronized boolean isRunning() {
        return task != null;
    }

    private void start() {
        if (task != null) {
            return;
        }
        reset();
        if (executor == null) {
            executor = Threads.timed("aggro-watch");
        }
        task = executor.scheduleWithFixedDelay(this::tickSafely, 0, TAIL_MILLIS, TimeUnit.MILLISECONDS);
    }

    private void stop() {
        if (task != null) {
            task.cancel(false);
            task = null;
        }
        reset();
    }

    synchronized void reset() {
        logs.clear();
        lastHostile.clear();
        lastThreat.clear();
        lastScan = null;
        firstScan = true;
    }

    private void tickSafely() {
        try {
            tick();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Aggro watch failed", e);
        }
    }

    void tick() {
        List<Alert> alerts = new ArrayList<>();
        List<Threat> threats = new ArrayList<>();
        synchronized (this) {
            Instant now = clock.instant();
            if (lastScan == null || Duration.between(lastScan, now).compareTo(RESCAN_INTERVAL) >= 0) {
                rescan();
                lastScan = now;
            }
            for (TailedLog log : logs.values()) {
                for (String line : log.tail().readNewLines()) {
                    read(log.characterId(), line, now, alerts, threats);
                }
            }
        }
        for (Alert alert : alerts) {
            for (Listener listener : listeners) {
                try {
                    listener.onAggro(alert);
                } catch (RuntimeException e) {
                    LOG.log(Level.WARNING, "Aggro listener failed", e);
                }
            }
        }
        for (Threat threat : threats) {
            for (Consumer<Threat> listener : threatListeners) {
                try {
                    listener.accept(threat);
                } catch (RuntimeException e) {
                    LOG.log(Level.WARNING, "A threat listener failed", e);
                }
            }
        }
    }

    private void read(long characterId, String line, Instant now, List<Alert> alerts, List<Threat> threats) {
        AggroLineParser.attack(line).ifPresent(attack -> {
            Instant previous = lastHostile.put(characterId, now);
            if (previous == null || Duration.between(previous, now).compareTo(QUIET_TIME) > 0) {
                alerts.add(new Alert(nameOf(characterId), attack.attacker(), now));
            }
            if (!attack.player()) {
                threaten(characterId, Kind.NPC_ATTACK, attack.attacker(), now, THREAT_QUIET_TIME, threats);
            } else if (!isOwn(attack.attacker())) {
                threaten(characterId, Kind.PLAYER_ATTACK, attack.attacker(), now, THREAT_QUIET_TIME, threats);
            }
        });
        AggroLineParser.decloakCause(line).ifPresent(cause ->
                threaten(characterId, Kind.DECLOAK, cause, now, DECLOAK_QUIET_TIME, threats));
    }

    private void threaten(long characterId, Kind kind, String source, Instant now, Duration quiet,
                          List<Threat> threats) {
        Instant previous = lastThreat.computeIfAbsent(kind, k -> new HashMap<>()).put(characterId, now);
        if (previous == null || Duration.between(previous, now).compareTo(quiet) > 0) {
            threats.add(new Threat(nameOf(characterId), kind, source));
        }
    }

    private boolean isOwn(String attacker) {
        int ticker = attacker.indexOf('[');
        if (ticker > 0) {
            return names.containsValue(attacker.substring(0, ticker).strip());
        }
        return names.values().stream().anyMatch(name -> attacker.equals(name) || attacker.startsWith(name + " "));
    }

    private String nameOf(long characterId) {
        String name = names.get(characterId);
        return name == null ? "Character " + characterId : name;
    }

    private void rescan() {
        Path dir = directory.get();
        if (dir == null || !Files.isDirectory(dir)) {
            return;
        }
        Map<Long, String> known = characters.get();
        names = known;
        Map<Long, Path> newest = new HashMap<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.txt")) {
            for (Path file : files) {
                Optional<Long> characterId = GameLogKillParser.extractCharacterId(file.getFileName().toString());
                if (characterId.isEmpty() || !known.containsKey(characterId.get())) {
                    continue;
                }
                Path current = newest.get(characterId.get());
                if (current == null || file.getFileName().toString().compareTo(current.getFileName().toString()) > 0) {
                    newest.put(characterId.get(), file);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "Couldn't list the Gamelogs in " + dir, e);
            return;
        }
        for (Map.Entry<Long, Path> entry : newest.entrySet()) {
            TailedLog current = logs.get(entry.getKey());
            if (current != null && current.tail().file().equals(entry.getValue())) {
                continue;
            }
            Path file = entry.getValue();
            long offset = firstScan || !LogTail.stillWritten(file) ? LogTail.sizeOf(file) : 0;
            logs.put(entry.getKey(), new TailedLog(entry.getKey(), new LogTail(file, StandardCharsets.UTF_8, offset)));
        }
        firstScan = false;
    }
}
