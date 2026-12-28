package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarMapFixture;
import com.evefarm.model.StarSystem;
import com.evefarm.ui.StarMapPins.Pin;
import com.evefarm.ui.StarMapPins.Tone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;

import javax.swing.JPanel;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static com.evefarm.model.StarMapFixture.AMARR;
import static com.evefarm.model.StarMapFixture.JITA;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

class StarMapPinsTest {

    private static final StarMap MAP = StarMapFixture.newEden();
    private static final long THERA = 31_000_005L;

    private final List<Integer> changes = new ArrayList<>();
    private SettingsDao settings;
    private StarMapPins pins;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        pins = opened();
    }

    private StarMapPins opened() {
        return new StarMapPins(new JPanel(), settings, () -> changes.add(pins.count()));
    }

    private static StarSystem system(long id) {
        return MAP.system(MAP.indexOf(id));
    }

    @Test
    void aPinIsThereAgainNextTimeUntilItIsRemoved() {
        pins.put(new Pin(JITA, Tone.GREEN, "  Market alt "));
        pins.put(new Pin(AMARR, Tone.BLUE, ""));
        pins.put(new Pin(JITA, Tone.VIOLET, "Staging"));

        StarMapPins later = opened();
        assertEquals(Map.of(MAP.indexOf(JITA), new Pin(JITA, Tone.VIOLET, "Staging"), MAP.indexOf(AMARR),
                new Pin(AMARR, Tone.BLUE, "")), later.on(MAP));
        assertEquals("Staging", later.noteOn(JITA));
        assertEquals("", later.noteOn(AMARR));
        assertEquals("", later.noteOn(THERA));

        pins.remove(JITA);
        assertFalse(opened().isPinned(JITA));
        assertTrue(opened().isPinned(AMARR));
        pins.clear();
        assertEquals(Map.of(), opened().on(MAP));
        assertEquals(List.of(1, 2, 2, 1, 0), changes);
    }

    @Test
    void aNoteHasNoSpacesAroundIt() {
        assertEquals("Market alt", new Pin(JITA, Tone.GREEN, "  Market alt ").note());
    }

    @Test
    void aPinOnASystemThatIsNotOnTheMapIsKeptButNotShown() {
        pins.put(new Pin(THERA, Tone.PINK, "Hole"));
        pins.put(new Pin(JITA, Tone.PINK, ""));

        assertEquals(List.of(MAP.indexOf(JITA)), List.copyOf(pins.on(MAP).keySet()));
        assertEquals(2, opened().count());
    }

    @Test
    void aSavedPinWithoutAColorIsRedAndWithoutANoteHasNone() {
        settings.set(SettingsDao.STAR_MAP_PINS, "[{\"system\":" + JITA + "}]");

        assertEquals(Map.of(MAP.indexOf(JITA), new Pin(JITA, Tone.RED, "")), opened().on(MAP));
    }

    private static Pin proposed(StarMapPins pins, long system) {
        List<Pin> proposed = new ArrayList<>();
        try (MockedStatic<StarMapPinDialog> dialogs = mockStatic(StarMapPinDialog.class)) {
            StarMapPinDialog dialog = mock(StarMapPinDialog.class);
            dialogs.when(() -> StarMapPinDialog.forNew(any(), any(), any(), any())).thenAnswer(call -> {
                assertEquals(system(system).name(), call.getArgument(1));
                proposed.add(call.getArgument(2));
                return dialog;
            });

            pins.ask(system(system));

            verify(dialog).setVisible(true);
        }
        return proposed.getFirst();
    }

    @Test
    void aNewPinHasTheColorOfTheLastOne() {
        assertEquals(new Pin(JITA, Tone.RED, ""), proposed(pins, JITA));

        pins.put(new Pin(JITA, Tone.AQUA, "Market"));
        assertEquals(new Pin(AMARR, Tone.AQUA, ""), proposed(pins, AMARR));

        pins.put(new Pin(THERA, Tone.ORANGE, ""));
        assertEquals(new Pin(AMARR, Tone.ORANGE, ""), proposed(opened(), AMARR));
    }

    @Test
    void thePinOfASystemIsChangedOrRemovedInItsDialog() {
        Pin before = new Pin(JITA, Tone.AQUA, "Market");
        pins.put(before);
        pins.put(new Pin(AMARR, Tone.RED, ""));
        try (MockedStatic<StarMapPinDialog> dialogs = mockStatic(StarMapPinDialog.class)) {
            StarMapPinDialog dialog = mock(StarMapPinDialog.class);
            dialogs.when(() -> StarMapPinDialog.forChange(any(), any(), any(), any(), any())).thenAnswer(call -> {
                assertEquals("Jita", call.getArgument(1));
                assertEquals(before, call.getArgument(2));
                call.<Consumer<Pin>>getArgument(3).accept(new Pin(JITA, Tone.PINK, "Hauler"));
                assertEquals("Hauler", pins.noteOn(JITA));
                call.<Runnable>getArgument(4).run();
                return dialog;
            });

            pins.ask(system(JITA));

            verify(dialog).setVisible(true);
        }
        assertFalse(pins.isPinned(JITA));
        assertTrue(pins.isPinned(AMARR));
        assertEquals(List.of(1, 2, 2, 1), changes);
    }

    private static void eachToneHasAColorOfItsOwn() {
        StarMapColors colors = StarMapColors.ofTheme();
        List<Color> seen = Arrays.stream(Tone.values()).map(tone -> tone.mark(colors).color()).toList();

        assertEquals(Tone.values().length, Stream.concat(seen.stream(), Stream.of(colors.background())).distinct()
                .count() - 1);
        assertTrue(Arrays.stream(Tone.values()).allMatch(tone -> tone.mark(colors).edge()
                .equals(colors.background())));
    }

    @Test
    void theColorsOfThePinsAreTellableApart() {
        eachToneHasAColorOfItsOwn();
        assertEquals(List.of("Red", "Orange", "Yellow", "Green", "Aqua", "Blue", "Violet", "Pink"),
                Arrays.stream(Tone.values()).map(Tone::toString).toList());
    }

    @Test
    @ExtendWith(NewEdenLook.class)
    void theColorsOfThePinsAreTellableApartInNewEdenToo() {
        eachToneHasAColorOfItsOwn();
    }
}
