package com.evefarm.ui;

import com.evefarm.auth.AuthService;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterCloneDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.ClonesApi;
import com.evefarm.esi.SkillCatalogApi;
import com.evefarm.model.CharacterClones;
import com.evefarm.model.TypeInfo;
import com.evefarm.service.CharacterService;
import com.evefarm.service.CloneService;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.LocationNameCacheService;
import com.evefarm.service.PriceService;
import com.evefarm.service.SkillCatalogService;
import com.evefarm.service.TypeNameCacheService;
import com.evefarm.ui.base.Mouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClonesPanelTest {

    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");
    private static final long PILOT = 42L;
    private static final long JITA = 60_003_760L;

    private Database database;
    private CharacterCloneDao clones;
    private ClonesPanel panel;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        clones = new CharacterCloneDao(database);
        new CharacterDao(database).upsert(PILOT, "Pilot", List.of(), "a");
        new LocationCacheDao(database).upsert(JITA, "Jita IV - Moon 4", "station", 30_000_142L);
    }

    private void save(long characterId, Instant lastJump) {
        clones.save(new CharacterClones(characterId, JITA, lastJump, NOW.minus(5, ChronoUnit.MINUTES), List.of(
                new CharacterClones.Clone(CharacterClones.CURRENT, null, null, List.of(9899)),
                new CharacterClones.Clone(7, JITA, "PvP", List.of(9941)))));
    }

    private void open() throws Exception {
        TypeNameCacheService names = mock(TypeNameCacheService.class);
        when(names.resolveType(anyInt())).thenAnswer(call -> new TypeInfo(call.getArgument(0),
                "Implant " + call.getArgument(0), "", "", 1));
        CloneService service = new CloneService(mock(ClonesApi.class), clones, new CharacterSkillDao(database),
                mock(SkillCatalogService.class), mock(SkillCatalogApi.class), mock(LocationNameCacheService.class),
                new LocationCacheDao(database), names, mock(PriceService.class));
        CharacterService characters = new CharacterService(mock(AuthService.class), new CharacterDao(database),
                new SettingsDao(database));
        SwingUtilities.invokeAndWait(() -> panel = new ClonesPanel(service, characters, mock(ItemIconService.class),
                Clock.fixed(NOW, ZoneOffset.UTC)));
    }

    private static <T extends Component> List<T> all(Container container, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component component : container.getComponents()) {
            if (!component.isVisible()) {
                continue;
            }
            if (type.isInstance(component)) {
                found.add(type.cast(component));
            }
            if (component instanceof Container inner) {
                found.addAll(all(inner, type));
            }
        }
        return found;
    }

    private List<String> texts() {
        return all(panel, JLabel.class).stream().map(JLabel::getText).filter(text -> text != null).toList();
    }

    private void until(BooleanSupplier condition) throws Exception {
        Instant deadline = Instant.now().plusSeconds(10);
        boolean[] met = new boolean[1];
        while (!met[0] && Instant.now().isBefore(deadline)) {
            Thread.sleep(2);
            SwingUtilities.invokeAndWait(() -> met[0] = condition.getAsBoolean());
        }
        assertTrue(met[0], () -> texts().toString());
    }

    private void click(String title) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Component shown = all(panel, JLabel.class).stream().filter(label -> title.equals(label.getText()))
                    .reduce((first, second) -> second).orElseThrow();
            while (shown.getMouseListeners().length == 0) {
                shown = shown.getParent();
            }
            JComponent line = (JComponent) shown;
            line.setSize(300, 40);
            Mouse.click(line, Mouse.at(20, 10), 1);
        });
    }

    @Test
    void aCharacterShowsItsCloneItsJumpClonesAndWhenItCanJump() throws Exception {
        save(PILOT, NOW.minus(20, ChronoUnit.HOURS));

        open();

        until(() -> texts().contains("Next clone jump in 4h"));
        assertTrue(texts().contains("Home: Jita IV - Moon 4"), texts()::toString);
        assertTrue(texts().contains("Implant 9899"), texts()::toString);
        assertTrue(texts().contains("PvP · 1 implant"), texts()::toString);
        assertTrue(texts().contains("1 jump clone  ·  0 of 1 character can jump now"), texts()::toString);
        assertFalse(texts().contains("Implant 9941"), "a jump clone starts closed");
    }

    @Test
    void openingAJumpCloneShowsItsImplants() throws Exception {
        save(PILOT, null);
        open();
        until(() -> texts().contains("Can jump clone now"));

        click("PvP · 1 implant");

        assertTrue(texts().contains("Implant 9941"), texts()::toString);

        click("PvP · 1 implant");

        assertFalse(texts().contains("Implant 9941"), texts()::toString);
    }

    @Test
    void aCharacterNotReadYetIsNamed() throws Exception {
        new CharacterDao(database).upsert(PILOT + 1, "Old Alt", List.of(), "b");
        save(PILOT, null);

        open();

        until(() -> texts().contains("Run Update > Skills to read the clones of Old Alt."));
    }

    @Test
    void withoutClonesItSaysHowToReadThem() throws Exception {
        open();

        until(() -> texts().stream().anyMatch(text -> text.contains("Run Update &gt; Skills")));
    }

    @Test
    void theClonesOfOneCharacterCanBeShown() throws Exception {
        new CharacterDao(database).upsert(PILOT + 1, "Second", List.of(), "b");
        save(PILOT, null);
        save(PILOT + 1, null);
        open();
        until(() -> texts().contains("Pilot") && texts().contains("Second"));

        SwingUtilities.invokeAndWait(() -> all(panel, CharacterCombo.class).getFirst().setSelectedItem("Pilot"));

        assertTrue(texts().contains("Pilot"));
        assertFalse(texts().contains("Second"), texts()::toString);
    }
}
