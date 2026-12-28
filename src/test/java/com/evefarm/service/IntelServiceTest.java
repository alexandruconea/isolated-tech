package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarMapFixture;
import com.evefarm.model.StarSystem;
import com.evefarm.util.Elsewhere;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedConstruction;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

class IntelServiceTest {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss").withZone(ZoneOffset.UTC);
    private static final String CHANNEL = "TEST.Intel";

    @TempDir
    Path logs;

    private final List<IntelService.Alert> alerts = new ArrayList<>();
    private final AtomicInteger changes = new AtomicInteger();
    private final AtomicInteger mapAsked = new AtomicInteger();
    private Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private StarMap map = StarMapFixture.newEden();
    private Database database;
    private SettingsDao settings;
    private IntelService intel;

    @BeforeEach
    void setUp() throws IOException {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        settings.set(SettingsDao.INTEL_CHANNELS, CHANNEL);
        Files.createDirectories(logs.resolve("Gamelogs"));
        Files.createDirectories(logs.resolve("Chatlogs"));
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now;
            }
        };
        intel = new IntelService(() -> logs.resolve("Gamelogs"), () -> Map.of(1L, "Mara Voss"), settings, () -> map,
                mapAsked::incrementAndGet, () -> List.of("Rifter", "Sabre"), clock);
        intel.addListener(changes::incrementAndGet);
        intel.addAlertListener(alerts::add);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    private void append(String channel, String text) throws IOException {
        Path file = logs.resolve("Chatlogs").resolve(channel + "_20261225_120000_1.txt");
        if (!Files.exists(file)) {
            Files.write(file, ("\uFEFF\r\n  Channel Name:    " + channel + "\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_16LE));
        }
        Files.write(file, text.getBytes(StandardCharsets.UTF_16LE), StandardOpenOption.APPEND);
    }

    private void say(String channel, Duration ago, String sender, String text) throws IOException {
        append(channel, "\uFEFF[ " + TIME.format(now.minus(ago)) + " ] " + sender + " > " + text + "\r\n");
    }

    private void jumpTo(String system) throws IOException {
        say("Local", Duration.ofMinutes(20), "EVE System", "Channel changed to Local : " + system);
    }

    private void report(String text) throws IOException {
        say(CHANNEL, Duration.ofSeconds(10), "Scout", text);
        intel.tick();
    }

    private StarSystem system(long id) {
        return map.find(id).orElseThrow();
    }

    @Test
    void readsWhatWasSaidAndWarnsHowFarItIsFromThePilot() throws IOException {
        jumpTo("Jita");

        report("Perimeter  Rifter +2");

        IntelService.Report report = intel.reports().getFirst();
        assertEquals(List.of(system(StarMapFixture.PERIMETER)), report.systems());
        assertEquals(List.of("Rifter"), report.ships());
        assertEquals(2, report.plus());
        assertEquals("Scout", report.sender());
        assertEquals(CHANNEL, report.channel());
        assertEquals(List.of(new IntelService.Pilot("Mara Voss", "Jita")), intel.pilots());
        assertEquals(List.of(new IntelService.Alert(report, system(StarMapFixture.PERIMETER),
                new IntelService.Nearest("Mara Voss", 1))), alerts);
        assertEquals(1, changes.get());
    }

    @Test
    void olderMessagesAreListedButRaiseNoAlert() throws IOException {
        jumpTo("Jita");
        say(CHANNEL, Duration.ofHours(2), "Scout", "Jita Sabre");
        say(CHANNEL, Duration.ofMinutes(3), "Scout", "Perimeter Sabre");

        intel.tick();

        assertEquals(List.of("Perimeter Sabre"), intel.reports().stream().map(IntelService.Report::text).toList());
        assertEquals(List.of(), alerts);
    }

    @Test
    void theSameSystemAlertsAgainOnlyAfterAWhileOrAfterAClear() throws IOException {
        jumpTo("Jita");
        report("Perimeter Sabre");
        report("Perimeter Sabre again");
        assertEquals(1, alerts.size());

        report("Perimeter clr");
        report("Perimeter Sabre back");
        assertEquals(2, alerts.size());

        now = now.plus(IntelService.REPEAT_AFTER);
        report("Perimeter Sabre still");
        assertEquals(3, alerts.size());
    }

    @Test
    void farSystemsQuestionsAndOwnMessagesDoNotAlert() throws IOException {
        jumpTo("Jita");
        settings.set(SettingsDao.ALERT_INTEL_JUMPS, "1");

        report("Ahbazon Sabre");
        report("Perimeter status?");
        say(CHANNEL, Duration.ofSeconds(5), "Mara Voss", "Niyabainen Sabre");
        say("Another", Duration.ofSeconds(5), "Scout", "Jita Sabre");
        intel.tick();

        assertEquals(3, intel.reports().size());
        assertEquals(List.of(), alerts);
    }

    @Test
    void aLineIsReadOnceItIsWritten() throws IOException {
        jumpTo("Jita");
        append(CHANNEL, "\uFEFF[ " + TIME.format(now) + " ] Scout > Peri");
        intel.tick();
        assertEquals(List.of(), intel.reports());

        append(CHANNEL, "meter\r\n");
        intel.tick();

        assertEquals("Perimeter", intel.reports().getFirst().text());
    }

    @Test
    void theNewestWordAboutASystemSaysWhetherItIsStillHostile() throws IOException {
        say(CHANNEL, Duration.ofMinutes(30), "Scout", "Urlen Sabre");
        say(CHANNEL, Duration.ofMinutes(4), "Scout", "Jita Sabre");
        say(CHANNEL, Duration.ofMinutes(4), "Scout", "Perimeter Sabre");
        say(CHANNEL, Duration.ofMinutes(1), "Scout", "Jita clr");

        intel.tick();

        assertEquals(List.of(StarMapFixture.PERIMETER), List.copyOf(intel.hostiles().keySet()));
    }

    @Test
    void asksForTheMapAndWaitsForIt() throws IOException {
        jumpTo("Jita");
        StarMap loaded = map;
        map = new StarMap(List.of(), List.of(), List.of());
        intel.tick();
        intel.tick();
        assertEquals(1, mapAsked.get());

        map = loaded;
        report("Perimeter Sabre");

        assertEquals(1, alerts.size());
    }

    @Test
    void tellsWhoPlaysWithoutChatLogging() throws IOException {
        DateTimeFormatter session = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC);
        Files.writeString(logs.resolve("Gamelogs").resolve(session.format(now) + "_1.txt"), "");
        intel.tick();
        assertEquals(List.of("Mara Voss"), intel.pilotsWithoutChatLog());

        Files.writeString(logs.resolve("Chatlogs").resolve("Local_" + session.format(now.minusSeconds(3)) + "_1.txt"),
                "");
        now = now.plus(Duration.ofMinutes(1));
        intel.tick();

        assertEquals(List.of(), intel.pilotsWithoutChatLog());
    }

    @Test
    void knowsWhichChannelsHaveAChatLog() throws IOException {
        settings.set(SettingsDao.INTEL_CHANNELS, CHANNEL + "\nNever.Joined");
        assertEquals(Optional.of(List.of(CHANNEL, "Never.Joined")), intel.loggedChannels().map(List::copyOf));

        jumpTo("Jita");
        say(CHANNEL, Duration.ofMinutes(1), "Scout", "Jita clr");
        say("Alliance", Duration.ofMinutes(1), "Someone", "o7");
        intel.tick();
        assertEquals(Optional.of(List.of("Alliance", CHANNEL)), intel.loggedChannels().map(List::copyOf));

        try (Stream<Path> files = Files.list(logs.resolve("Chatlogs"))) {
            for (Path file : files.toList()) {
                Files.delete(file);
            }
        }
        Files.delete(logs.resolve("Chatlogs"));
        now = now.plus(Duration.ofMinutes(1));
        intel.tick();

        assertEquals(Optional.empty(), intel.loggedChannels());
    }

    @Test
    void whileALogIsReadTheWindowDoesNotWait() throws IOException {
        jumpTo("Jita");
        List<Object> asked = new ArrayList<>();
        try (MockedConstruction<LogTail> ignored = mockConstruction(LogTail.class, (log, context) ->
                when(log.readNewLines()).thenAnswer(call -> {
                    asked.add(Elsewhere.inTheBackground(intel::reports));
                    asked.add(Elsewhere.inTheBackground(intel::pilotsWithoutChatLog));
                    return List.of();
                }))) {
            intel.tick();
        }

        assertEquals(List.of(List.of(), List.of()), asked);
    }

    @Test
    void whatWasReadIsKeptWhenTheChannelsChangeMeanwhile() throws IOException {
        say(CHANNEL, Duration.ofSeconds(10), "Scout", "the line below is read instead");
        Queue<String> unread = new ConcurrentLinkedQueue<>(List.of(
                "[ " + TIME.format(now.minusSeconds(10)) + " ] Scout > Perimeter Sabre"));
        try (MockedConstruction<LogTail> ignored = mockConstruction(LogTail.class, (log, context) -> {
            when(log.file()).thenReturn((Path) context.arguments().getFirst());
            when(log.readNewLines()).thenAnswer(call -> {
                List<String> lines = Optional.ofNullable(unread.poll()).stream().toList();
                if (!lines.isEmpty()) {
                    Elsewhere.inTheBackground(() -> {
                        intel.chooseChannels(List.of(CHANNEL, "Other"));
                        return null;
                    });
                }
                return lines;
            });
        })) {
            intel.tick();
        }
        List<String> heard = intel.reports().stream().map(IntelService.Report::text).toList();
        intel.chooseChannels(List.of());

        assertEquals(List.of("Perimeter Sabre"), heard);
    }

    @Test
    void readsOnlyWhileChannelsAreChosen() {
        assertFalse(intel.isRunning());

        intel.chooseChannels(List.of(CHANNEL, "Other"));
        assertTrue(intel.isRunning());
        assertEquals(List.of(CHANNEL, "Other"), intel.channels());

        intel.chooseChannels(List.of());
        assertFalse(intel.isRunning());
        assertEquals(IntelService.DEFAULT_ALERT_JUMPS, intel.alertJumps());
    }
}
