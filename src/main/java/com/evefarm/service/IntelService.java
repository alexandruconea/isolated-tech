package com.evefarm.service;

import com.evefarm.db.dao.AbyssalRunDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarSystem;
import com.evefarm.util.Threads;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class IntelService {

    public record Report(Instant at, String channel, String sender, String text, List<StarSystem> systems,
                         List<String> ships, int plus, boolean clear, boolean question) {
    }

    public record Pilot(String name, String system) {
    }

    public record Nearest(String characterName, int jumps) {
    }

    public record Alert(Report report, StarSystem system, Nearest nearest) {
    }

    private record Tail(long characterId, String channel, LogTail log) {
    }

    private record ChatFile(ChatLogs.Name name, Path file) {
    }

    private record Listing(Map<Long, String> names, Map<Long, String> gameSessions, Map<Long, String> localSessions,
                           Map<Long, Instant> activity, Map<String, Tail> followed, Set<String> logged,
                           boolean chatLogFolderMissing) {
    }

    static final Duration KEPT = Duration.ofHours(1);
    static final Duration LIVE = Duration.ofMinutes(2);
    static final Duration REPEAT_AFTER = Duration.ofMinutes(5);
    public static final Duration SHOWN_ON_MAP = Duration.ofMinutes(10);
    static final Duration STILL_IN_GAME = Duration.ofHours(4);
    static final Duration PLAYED_LATELY = Duration.ofDays(7);
    private static final Duration LOGS_OPEN_WITHIN = Duration.ofMinutes(10);
    private static final DateTimeFormatter SESSION = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    public static final int DEFAULT_ALERT_JUMPS = 5;

    private static final Logger LOG = Logger.getLogger(IntelService.class.getName());
    private static final long TAIL_MILLIS = 1000;
    private static final Duration RESCAN = Duration.ofSeconds(5);
    private static final Duration SHIPS_READ_AGAIN = Duration.ofMinutes(10);
    private static final Duration MAP_ASKED_AGAIN = Duration.ofMinutes(1);
    private static final long RECENT_BYTES = 64 * 1024;
    private static final long LOCAL_BYTES = 1024 * 1024;
    private static final int MOST_REPORTS = 300;
    private static final int MOST_REMEMBERED = 2000;
    private static final int MOST_DISTANCES = 64;
    private static final String GAME = "EVE System";
    private static final String MOVED_TO = "Channel changed to Local : ";

    private final Supplier<Path> gameLogs;
    private final Supplier<Map<Long, String>> characters;
    private final SettingsDao settingsDao;
    private final Supplier<StarMap> starMap;
    private final Runnable loadMap;
    private final Supplier<List<String>> shipNames;
    private final Clock clock;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<Alert>> alertListeners = new CopyOnWriteArrayList<>();

    private final Map<String, Tail> tails = new LinkedHashMap<>();
    private final List<Report> reports = new ArrayList<>();
    private final Set<String> heard = new LinkedHashSet<>();
    private final Map<Long, String> places = new HashMap<>();
    private final Map<Long, Instant> activity = new HashMap<>();
    private final Map<Long, Instant> alerted = new HashMap<>();
    private final Map<Long, String> gameSessions = new HashMap<>();
    private final Map<Long, String> localSessions = new HashMap<>();
    private final Map<Integer, int[]> distances = new HashMap<>();
    private StarMap distancesOf;
    private Map<Long, String> names = Map.of();
    private Set<String> logged;
    private boolean chatLogFolderMissing;
    private int generation;
    private volatile Map<String, String> ships = Map.of();
    private Instant shipsRead;
    private Instant lastScan;
    private Instant mapAsked;
    private ScheduledExecutorService executor;
    private ScheduledFuture<?> task;

    public IntelService(KillService killService, CharacterDao characterDao, SettingsDao settingsDao,
                        StarMapService starMapService, IndustryCatalogService industryCatalogService,
                        AbyssalRunDao abyssalRunDao) {
        this(killService::gameLogDirectory, () -> {
            Map<Long, String> known = new HashMap<>();
            for (EveCharacter character : characterDao.listAll()) {
                known.put(character.characterId(), character.characterName());
            }
            return known;
        }, settingsDao, starMapService::saved, starMapService::refreshIfStale, () -> {
            try {
                industryCatalogService.refreshIfStale();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Couldn't download the item data - some ship names may be missed", e);
            }
            return abyssalRunDao.listShipNames();
        }, Clock.systemUTC());
    }

    IntelService(Supplier<Path> gameLogs, Supplier<Map<Long, String>> characters, SettingsDao settingsDao,
                 Supplier<StarMap> starMap, Runnable loadMap, Supplier<List<String>> shipNames, Clock clock) {
        this.gameLogs = gameLogs;
        this.characters = characters;
        this.settingsDao = settingsDao;
        this.starMap = starMap;
        this.loadMap = loadMap;
        this.shipNames = shipNames;
        this.clock = clock;
    }

    public void addListener(Runnable listener) {
        listeners.add(listener);
    }

    public void addAlertListener(Consumer<Alert> listener) {
        alertListeners.add(listener);
    }

    public Path chatLogFolder() {
        return ChatLogs.folder(gameLogs.get());
    }

    public List<String> channels() {
        return Arrays.stream(settingsDao.getOrDefault(SettingsDao.INTEL_CHANNELS, "").split("\n"))
                .map(String::strip).filter(channel -> !channel.isEmpty()).toList();
    }

    public void chooseChannels(Collection<String> chosen) {
        settingsDao.set(SettingsDao.INTEL_CHANNELS, String.join("\n", chosen));
        apply();
    }

    public int alertJumps() {
        return Math.clamp(settingsDao.getInt(SettingsDao.ALERT_INTEL_JUMPS, DEFAULT_ALERT_JUMPS), 0, 50);
    }

    public void apply() {
        switchOnOrOff();
        listeners.forEach(Runnable::run);
    }

    private synchronized void switchOnOrOff() {
        generation++;
        if (channels().isEmpty()) {
            stop();
        } else {
            start();
            lastScan = null;
        }
    }

    synchronized boolean isRunning() {
        return task != null;
    }

    private void start() {
        if (task != null) {
            return;
        }
        if (executor == null) {
            executor = Threads.timed("intel");
        }
        task = executor.scheduleWithFixedDelay(this::tickSafely, 0, TAIL_MILLIS, TimeUnit.MILLISECONDS);
    }

    private void stop() {
        if (task != null) {
            task.cancel(false);
            task = null;
        }
        tails.clear();
        reports.clear();
        heard.clear();
        places.clear();
        activity.clear();
        alerted.clear();
        gameSessions.clear();
        localSessions.clear();
        distances.clear();
        logged = null;
        chatLogFolderMissing = false;
        lastScan = null;
    }

    private void tickSafely() {
        try {
            tick();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Reading the intel channels failed", e);
        }
    }

    void tick() {
        StarMap map = starMap.get();
        if (map.isEmpty()) {
            Instant now = clock.instant();
            if (mapAsked == null || Duration.between(mapAsked, now).compareTo(MAP_ASKED_AGAIN) >= 0) {
                mapAsked = now;
                loadMap.run();
            }
            return;
        }
        readShipNamesWhenDue();
        int asked;
        boolean due;
        synchronized (this) {
            asked = generation;
            due = lastScan == null || Duration.between(lastScan, clock.instant()).compareTo(RESCAN) >= 0;
        }
        Listing listing = due ? list() : null;
        boolean changed = false;
        List<Tail> localFirst;
        synchronized (this) {
            if (asked != generation) {
                return;
            }
            if (listing != null) {
                changed = follow(listing);
                lastScan = clock.instant();
            }
            localFirst = tails.values().stream()
                    .sorted(Comparator.comparing(tail -> !isLocal(tail.channel())))
                    .toList();
        }
        Map<Tail, List<String>> written = new LinkedHashMap<>();
        localFirst.forEach(tail -> written.put(tail, tail.log().readNewLines()));
        List<Alert> raised = new ArrayList<>();
        synchronized (this) {
            changed |= take(written, map, raised);
        }
        if (changed) {
            listeners.forEach(Runnable::run);
        }
        for (Alert alert : raised) {
            for (Consumer<Alert> listener : alertListeners) {
                try {
                    listener.accept(alert);
                } catch (RuntimeException e) {
                    LOG.log(Level.WARNING, "An intel alert listener failed", e);
                }
            }
        }
    }

    private void readShipNamesWhenDue() {
        Instant now = clock.instant();
        if (shipsRead != null && Duration.between(shipsRead, now).compareTo(SHIPS_READ_AGAIN) < 0) {
            return;
        }
        shipsRead = now;
        Map<String, String> read = new HashMap<>();
        shipNames.get().forEach(ship -> read.put(ship.toLowerCase(Locale.ROOT), ship));
        ships = read;
    }

    private boolean take(Map<Tail, List<String>> written, StarMap map, List<Alert> raised) {
        Instant now = clock.instant();
        IntelParser parser = new IntelParser(map, ships);
        boolean changed = false;
        for (Map.Entry<Tail, List<String>> entry : written.entrySet()) {
            Tail tail = entry.getKey();
            if (!tails.containsValue(tail)) {
                continue;
            }
            for (String line : entry.getValue()) {
                Optional<ChatLogs.Message> message = ChatLogs.message(line);
                if (message.isEmpty()) {
                    continue;
                }
                changed |= isLocal(tail.channel())
                        ? moved(tail.characterId(), message.get())
                        : hear(tail.channel(), message.get(), parser, map, now, raised);
            }
        }
        return changed | reports.removeIf(report -> report.at().isBefore(now.minus(KEPT)));
    }

    private boolean moved(long characterId, ChatLogs.Message message) {
        if (!GAME.equals(message.sender()) || !message.text().startsWith(MOVED_TO)) {
            return false;
        }
        String system = message.text().substring(MOVED_TO.length()).replace("*", "").strip();
        return !system.equals(places.put(characterId, system));
    }

    private boolean hear(String channel, ChatLogs.Message message, IntelParser parser, StarMap map, Instant now,
                         List<Alert> raised) {
        if (GAME.equals(message.sender()) || message.at().isBefore(now.minus(KEPT))) {
            return false;
        }
        if (!heard.add(channel.toLowerCase(Locale.ROOT) + '\n' + message.at() + '\n' + message.sender() + '\n'
                + message.text())) {
            return false;
        }
        if (heard.size() > MOST_REMEMBERED) {
            heard.remove(heard.iterator().next());
        }
        IntelParser.Mention mention = parser.parse(message.text());
        Report report = new Report(message.at(), channel, message.sender(), message.text(), mention.systems(),
                mention.ships(), mention.plus(), mention.clear(), mention.question());
        reports.add(report);
        reports.sort(Comparator.comparing(Report::at).reversed());
        if (reports.size() > MOST_REPORTS) {
            reports.removeLast();
        }
        if (report.question()) {
            return true;
        }
        if (report.clear()) {
            report.systems().forEach(system -> alerted.remove(system.id()));
        } else if (!message.at().isBefore(now.minus(LIVE)) && !names.containsValue(message.sender())) {
            alert(report, map, now).ifPresent(raised::add);
        }
        return true;
    }

    private Optional<Alert> alert(Report report, StarMap map, Instant now) {
        int most = alertJumps();
        Optional<Alert> closest = report.systems().stream()
                .flatMap(system -> nearest(system, map).stream()
                        .map(nearest -> new Alert(report, system, nearest)))
                .filter(alert -> alert.nearest().jumps() <= most)
                .min(Comparator.comparingInt(alert -> alert.nearest().jumps()));
        return closest.filter(alert -> {
            Instant before = alerted.get(alert.system().id());
            if (before != null && Duration.between(before, now).compareTo(REPEAT_AFTER) < 0) {
                return false;
            }
            alerted.put(alert.system().id(), now);
            return true;
        });
    }

    public synchronized List<Report> reports() {
        List<String> chosen = channels();
        return reports.stream()
                .filter(report -> chosen.stream().anyMatch(channel -> channel.equalsIgnoreCase(report.channel())))
                .toList();
    }

    public synchronized List<Pilot> pilots() {
        Instant now = clock.instant();
        return places.entrySet().stream()
                .filter(entry -> names.containsKey(entry.getKey()) && inGame(entry.getKey(), now))
                .map(entry -> new Pilot(names.get(entry.getKey()), entry.getValue()))
                .sorted(Comparator.comparing(Pilot::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public synchronized Optional<Collection<String>> loggedChannels() {
        if (chatLogFolderMissing) {
            return Optional.empty();
        }
        return Optional.of(logged == null ? channels() : List.copyOf(logged));
    }

    public synchronized List<String> pilotsWithoutChatLog() {
        Instant lately = clock.instant().minus(PLAYED_LATELY);
        List<String> without = new ArrayList<>();
        gameSessions.forEach((characterId, session) -> {
            String name = names.get(characterId);
            Optional<LocalDateTime> played = session(session);
            if (name == null || played.isEmpty() || played.get().toInstant(ZoneOffset.UTC).isBefore(lately)) {
                return;
            }
            boolean logged = session(localSessions.get(characterId))
                    .map(local -> !local.isBefore(played.get().minus(LOGS_OPEN_WITHIN)))
                    .orElse(false);
            if (!logged) {
                without.add(name);
            }
        });
        without.sort(String.CASE_INSENSITIVE_ORDER);
        return without;
    }

    private static Optional<LocalDateTime> session(String text) {
        if (text == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDateTime.parse(text, SESSION));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    public synchronized Optional<Nearest> nearest(StarSystem system) {
        return nearest(system, starMap.get());
    }

    public synchronized Map<Long, Report> hostiles() {
        Instant oldest = clock.instant().minus(SHOWN_ON_MAP);
        Map<Long, Report> hostiles = new LinkedHashMap<>();
        Set<Long> settled = new HashSet<>();
        for (Report report : reports()) {
            if (report.question() || report.at().isBefore(oldest)) {
                continue;
            }
            for (StarSystem system : report.systems()) {
                if (settled.add(system.id()) && !report.clear()) {
                    hostiles.put(system.id(), report);
                }
            }
        }
        return hostiles;
    }

    private static boolean isLocal(String channel) {
        return ChatLogs.LOCAL.equalsIgnoreCase(channel);
    }

    private boolean inGame(long characterId, Instant now) {
        Instant seen = activity.get(characterId);
        return seen != null && seen.isAfter(now.minus(STILL_IN_GAME));
    }

    private Optional<Nearest> nearest(StarSystem system, StarMap map) {
        int target = map.indexOf(system.id());
        if (target < 0) {
            return Optional.empty();
        }
        return pilots().stream()
                .flatMap(pilot -> map.find(pilot.system()).stream().map(where -> {
                    int away = distancesFrom(map, map.indexOf(where.id()))[target];
                    return new Nearest(pilot.name(), away);
                }))
                .filter(nearest -> nearest.jumps() >= 0)
                .min(Comparator.comparingInt(Nearest::jumps));
    }

    private int[] distancesFrom(StarMap map, int from) {
        if (map != distancesOf || distances.size() >= MOST_DISTANCES) {
            distances.clear();
            distancesOf = map;
        }
        return distances.computeIfAbsent(from, map::jumpsFrom);
    }

    private Listing list() {
        Map<Long, String> known = characters.get();
        Path gameLogFolder = gameLogs.get();
        Map<Long, String> played = new HashMap<>();
        Map<Long, Instant> active = new HashMap<>();
        newestGameLogs(gameLogFolder, known.keySet()).forEach((characterId, file) -> {
            String name = file.getFileName().toString();
            played.put(characterId, name.substring(0, Math.min(name.length(), 15)));
            noteActivity(active, characterId, file);
        });
        Path folder = ChatLogs.folder(gameLogFolder);
        if (!Files.isDirectory(folder)) {
            return new Listing(known, played, Map.of(), active, null, null, true);
        }
        List<String> chosen = channels();
        Map<String, ChatFile> newest = new HashMap<>();
        Map<Long, String> locals = new HashMap<>();
        Set<String> found = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.txt")) {
            for (Path file : files) {
                Optional<ChatLogs.Name> read = ChatLogs.name(file);
                if (read.isEmpty()) {
                    continue;
                }
                ChatLogs.Name name = read.get();
                boolean local = isLocal(name.channel());
                if (!local) {
                    found.add(name.channel());
                }
                if (local ? !known.containsKey(name.characterId())
                        : chosen.stream().noneMatch(channel -> channel.equalsIgnoreCase(name.channel()))) {
                    continue;
                }
                if (local) {
                    locals.merge(name.characterId(), name.session(), IntelService::later);
                }
                newest.merge(name.channel().toLowerCase(Locale.ROOT) + '/' + name.characterId(),
                        new ChatFile(name, file),
                        (a, b) -> a.name().session().compareTo(b.name().session()) >= 0 ? a : b);
            }
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "Couldn't list the chat logs in " + folder, e);
            return new Listing(known, played, Map.of(), active, null, null, false);
        }
        newest.values().stream().filter(chat -> isLocal(chat.name().channel()))
                .forEach(chat -> noteActivity(active, chat.name().characterId(), chat.file()));
        Map<String, Tail> followed = new HashMap<>();
        newest.forEach((key, chat) -> followed.put(key, tail(chat)));
        return new Listing(known, played, locals, active, followed, found, false);
    }

    private static Tail tail(ChatFile chat) {
        ChatLogs.Name name = chat.name();
        long recent = isLocal(name.channel()) ? LOCAL_BYTES : RECENT_BYTES;
        long from = Math.max(0, LogTail.sizeOf(chat.file()) - recent);
        return new Tail(name.characterId(), name.channel(),
                new LogTail(chat.file(), StandardCharsets.UTF_16LE, from));
    }

    private boolean follow(Listing listing) {
        names = listing.names();
        gameSessions.putAll(listing.gameSessions());
        listing.localSessions().forEach((id, session) -> localSessions.merge(id, session, IntelService::later));
        listing.activity().forEach((id, at) -> activity.merge(id, at, (a, b) -> a.isAfter(b) ? a : b));
        boolean changed = chatLogFolderMissing != listing.chatLogFolderMissing();
        chatLogFolderMissing = listing.chatLogFolderMissing();
        if (listing.followed() == null) {
            return changed;
        }
        changed |= !listing.logged().equals(logged);
        logged = listing.logged();
        changed |= tails.keySet().retainAll(listing.followed().keySet());
        for (Map.Entry<String, Tail> entry : listing.followed().entrySet()) {
            Tail current = tails.get(entry.getKey());
            if (current == null || !current.log().file().equals(entry.getValue().log().file())) {
                tails.put(entry.getKey(), entry.getValue());
                changed = true;
            }
        }
        return changed;
    }

    private static Map<Long, Path> newestGameLogs(Path gameLogFolder, Set<Long> characterIds) {
        Map<Long, Path> newest = new HashMap<>();
        if (!Files.isDirectory(gameLogFolder)) {
            return newest;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(gameLogFolder, "*.txt")) {
            for (Path file : files) {
                GameLogKillParser.extractCharacterId(file.getFileName().toString())
                        .filter(characterIds::contains)
                        .ifPresent(id -> newest.merge(id, file, (a, b) -> a.getFileName().toString()
                                .compareTo(b.getFileName().toString()) >= 0 ? a : b));
            }
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.FINE, "Couldn't list the Gamelogs in " + gameLogFolder, e);
            newest.clear();
        }
        return newest;
    }

    private static String later(String a, String b) {
        return a.compareTo(b) >= 0 ? a : b;
    }

    private static void noteActivity(Map<Long, Instant> activity, long characterId, Path file) {
        try {
            Instant modified = Files.getLastModifiedTime(file).toInstant();
            activity.merge(characterId, modified, (a, b) -> a.isAfter(b) ? a : b);
        } catch (IOException e) {
            LOG.log(Level.FINE, "Couldn't read the time of " + file, e);
        }
    }
}
