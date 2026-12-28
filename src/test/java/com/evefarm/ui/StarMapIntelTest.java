package com.evefarm.ui;

import com.evefarm.model.StarMapFixture;
import com.evefarm.model.StarSystem;
import com.evefarm.service.IntelService;
import com.evefarm.service.StarMapLiveService.Live;
import com.evefarm.ui.StarMapFacts.Fact;
import com.evefarm.ui.StarMapOverlayScene.Crew;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedConstruction;

import javax.swing.SwingUtilities;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static com.evefarm.model.StarMapFixture.AHBAZON;
import static com.evefarm.model.StarMapFixture.JITA;
import static com.evefarm.model.StarMapFixture.PERIMETER;
import static com.evefarm.ui.StarMapOverlayFixture.at;
import static com.evefarm.ui.StarMapOverlayFixture.scene;
import static com.evefarm.ui.StarMapOverlayFixture.settings;
import static com.evefarm.ui.StarMapOverlayFixture.texts;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

class StarMapIntelTest {

    private static final Instant NOW = Instant.parse("2026-12-25T18:00:00Z");

    private static StarSystem system(long id) {
        return StarMapFixture.newEden().find(id).orElseThrow();
    }

    private static IntelService.Report report(Duration ago, String text, boolean clear, boolean question,
                                              Long... systems) {
        return new IntelService.Report(NOW.minus(ago), "TEST.Intel", "Scout", text,
                List.of(systems).stream().map(StarMapIntelTest::system).toList(), List.of("Sabre"), 2, clear, question);
    }

    @Test
    void aRowSaysWhereHowFarAndHowLongAgo() {
        StarMapIntelPane.Entry entry = StarMapIntelPane.entry(
                report(Duration.ofMinutes(3), "Perimeter Sabre +2", false, false, PERIMETER), OptionalInt.of(1), NOW);

        assertEquals(StarMapIntelPane.Tone.HOSTILE, entry.tone());
        assertEquals("Perimeter  ·  1 jump  ·  3m ago", entry.title());
        assertEquals("Scout: Perimeter Sabre +2", entry.below());
    }

    @Test
    void theToneTellsClearOlderAndTalkApart() {
        StarMapIntelPane.Entry clear = StarMapIntelPane.entry(
                report(Duration.ofMinutes(2), "Jita clr", true, false, JITA), OptionalInt.of(0), NOW);
        assertEquals(StarMapIntelPane.Tone.CLEAR, clear.tone());
        assertEquals("Jita clear  ·  your system  ·  2m ago", clear.title());

        assertEquals(StarMapIntelPane.Tone.EARLIER, StarMapIntelPane.entry(
                report(Duration.ofMinutes(30), "Jita Sabre", false, false, JITA), OptionalInt.empty(), NOW).tone());

        StarMapIntelPane.Entry talk = StarMapIntelPane.entry(
                report(Duration.ofMinutes(1), "anyone on?", false, true), OptionalInt.empty(), NOW);
        assertEquals(StarMapIntelPane.Tone.TALK, talk.tone());
        assertEquals("TEST.Intel  ·  1m ago", talk.title());
    }

    @Test
    void theNoteSaysWhatIsMissing() {
        assertTrue(StarMapIntelPane.note(List.of(), null, List.of()).startsWith("Choose your intel channels"));
        assertTrue(StarMapIntelPane.note(List.of("A"), null, List.of()).contains("Chatlogs folder wasn't found"));
        assertEquals("Reading A, B.", StarMapIntelPane.note(List.of("A", "B"), Set.of("a", "b"), List.of()));
        assertEquals("No chat log yet for B - join it in game.",
                StarMapIntelPane.note(List.of("A", "B"), Set.of("A"), List.of()));
        assertTrue(StarMapIntelPane.note(List.of("A"), Set.of("A"), List.of("Mara Voss"))
                .startsWith("EVE isn't writing chat logs for Mara Voss."));
    }

    @Test
    void aRingFadesAsTheReportAges() {
        assertEquals(1.0, StarMapIntelPane.strength(NOW, NOW));
        assertEquals(0.25, StarMapIntelPane.strength(NOW.minus(IntelService.SHOWN_ON_MAP), NOW));
        assertTrue(StarMapIntelPane.strength(NOW.minus(Duration.ofMinutes(5)), NOW) < 1);
    }

    @Test
    void theToolTipIsTheMessageAsItWasWritten() {
        String toolTip = StarMapIntelPane.toolTip(report(Duration.ZERO, "<b>Jita</b>", false, false, JITA));

        assertTrue(toolTip.startsWith("TEST.Intel  ·  "), toolTip);
        assertTrue(toolTip.endsWith(" EVE\nScout: <b>Jita</b>"), toolTip);
    }

    @Test
    void theCardOfASystemSaysWhatWasReportedThere() {
        assertEquals(List.of(), StarMapFacts.intel(null, NOW));
        assertEquals(List.of(new Fact("Reported hostile", "4m ago  ·  +2  ·  Sabre")),
                StarMapFacts.intel(report(Duration.ofMinutes(4), "Jita Sabre +2", false, false, JITA), NOW));
    }

    @Test
    void theOverlayWarnsAboutTheHostilesNearby() {
        StarMapOverlayScene calm = scene(JITA, List.of(), Live.NONE, Crew.NOBODY, settings());
        Set<Integer> reported = Set.of(at(JITA), at(PERIMETER), at(AHBAZON));

        StarMapOverlayScene warned = calm.warning(reported, 1, true);

        assertEquals(List.of("Hostile reported here", "Hostile in Perimeter, 1 jump away"),
                texts(warned).subList(texts(calm).size(), texts(warned).size()));
        assertEquals(reported, warned.hostiles());
        assertEquals(texts(calm), texts(calm.warning(reported, 5, false)));
        assertEquals(calm, calm.warning(Set.of(), 5, true));
    }

    @Test
    void theChatLogsAreLookedThroughInTheBackground(@TempDir Path chatLogs) throws Exception {
        Files.createFile(chatLogs.resolve("Alliance_20261225_120000_1.txt"));
        List<Boolean> inTheWindow = new CopyOnWriteArrayList<>();
        IntelService intel = mock(IntelService.class);
        when(intel.chatLogFolder()).thenAnswer(call -> {
            inTheWindow.add(SwingUtilities.isEventDispatchThread());
            return chatLogs;
        });
        List<Object> found = new CopyOnWriteArrayList<>();
        List<MockedConstruction<IntelChannelsDialog>> dialogs = new ArrayList<>();
        SwingUtilities.invokeAndWait(() -> {
            dialogs.add(mockConstruction(IntelChannelsDialog.class,
                    (dialog, context) -> found.add(context.arguments().get(1))));
            Parts.button(new StarMapIntelPane(intel, systems -> {
            }), "Channels...").doClick();
        });
        try {
            Parts.until(() -> !found.isEmpty(), () -> found);
        } finally {
            SwingUtilities.invokeAndWait(() -> dialogs.getFirst().close());
        }

        assertEquals(List.of(Set.of("Alliance")), found);
        assertEquals(List.of(false), inTheWindow);
    }

    @Test
    void theChannelsOfferedAreTheOnesFoundAndTheOnesChosen() {
        assertEquals(List.of("Alliance", "delve.intel", "typed.in"), IntelChannelsDialog.offered(
                List.of("delve.intel", "Alliance"), List.of("typed.in", "DELVE.intel")).stream()
                .map(channel -> channel.equalsIgnoreCase("delve.intel") ? "delve.intel" : channel).toList());
    }
}
