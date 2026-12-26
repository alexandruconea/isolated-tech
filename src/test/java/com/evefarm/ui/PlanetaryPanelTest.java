package com.evefarm.ui;

import com.evefarm.auth.AuthService;
import com.evefarm.auth.OAuthConfig;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.PlanetColonyDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.PlanetsApi;
import com.evefarm.service.CharacterService;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.LocationNameCacheService;
import com.evefarm.service.PlanetCatalogService;
import com.evefarm.service.PlanetFixtures;
import com.evefarm.service.PlanetaryService;
import com.evefarm.service.PriceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanetaryPanelTest {

    private static final Instant NOW = Instant.parse("2026-10-08T12:00:00Z");
    private static final long PILOT = 42L;

    private Database database;
    private SettingsDao settings;
    private PlanetColonyDao colonies;
    private PlanetaryPanel panel;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        colonies = new PlanetColonyDao(database);
        new CharacterDao(database).upsert(PILOT, "Pilot", List.of(OAuthConfig.PLANETS_SCOPE), "a");
    }

    private static PlanetColonyDao.Entry colony(long planetId, String name, long extractorEndsInHours) {
        return new PlanetColonyDao.Entry(planetId, 30_002_537L, "barren", name, 4,
                NOW.minus(1, ChronoUnit.HOURS).toString(), PlanetFixtures.extractorLayout(
                NOW.minus(1, ChronoUnit.DAYS), NOW.plus(extractorEndsInHours, ChronoUnit.HOURS)));
    }

    private void open() throws Exception {
        CharacterDao characters = new CharacterDao(database);
        PlanetCatalogService catalog = mock(PlanetCatalogService.class);
        when(catalog.catalog()).thenReturn(PlanetFixtures.catalog());
        PlanetaryService service = new PlanetaryService(mock(AuthService.class), characters,
                new PlanetsApi(new EsiHttpClient()), colonies, catalog, mock(LocationNameCacheService.class),
                mock(PriceService.class));
        CharacterService characterService = new CharacterService(mock(AuthService.class), characters, settings);
        SwingUtilities.invokeAndWait(() -> panel = new PlanetaryPanel(service, characterService, settings,
                mock(ItemIconService.class), Clock.fixed(NOW, ZoneOffset.UTC)));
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

    private List<String> planets() {
        return texts().stream().filter(text -> text.startsWith("Uedama ")).toList();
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

    private void tickOnlyAttention() throws Exception {
        SwingUtilities.invokeAndWait(() -> all(panel, AbstractButton.class).stream()
                .filter(button -> "Only colonies that need attention".equals(button.getText()))
                .findFirst().orElseThrow().doClick());
    }

    @Test
    void theColonyThatStopsFirstComesFirst() throws Exception {
        colonies.replaceForCharacter(PILOT, List.of(colony(1, "Uedama III", 72), colony(2, "Uedama IV", 3)));

        open();
        until(() -> planets().size() == 2);

        assertEquals(List.of("Uedama IV", "Uedama III"), planets());
        assertTrue(texts().contains("Extractor stops in 3h"), texts()::toString);
        assertTrue(texts().contains("Extractor stops in 3d"), texts()::toString);
        assertTrue(texts().stream().anyMatch(text -> text.startsWith("2 colonies  ·  1 needs attention")),
                texts()::toString);
    }

    @Test
    void theQuietColoniesCanBeLeftOutAndTheChoiceIsKept() throws Exception {
        colonies.replaceForCharacter(PILOT, List.of(colony(1, "Uedama III", 72), colony(2, "Uedama IV", 3)));
        open();
        until(() -> planets().size() == 2);

        tickOnlyAttention();

        assertEquals(List.of("Uedama IV"), planets());
        assertEquals("true", settings.getOrDefault(SettingsDao.PLANETARY_ONLY_ATTENTION, "false"));
    }

    @Test
    void fastForwardingShowsWhatWillHaveStopped() throws Exception {
        colonies.replaceForCharacter(PILOT, List.of(colony(1, "Uedama III", 72)));
        open();
        until(() -> planets().size() == 1);

        SwingUtilities.invokeAndWait(() -> all(panel, JSlider.class).getFirst().setValue(96));

        assertTrue(texts().contains("Extractor stopped 1d ago"), texts()::toString);
        assertTrue(texts().stream().anyMatch(text -> text.startsWith("In 4d (")), texts()::toString);
    }

    @Test
    void withoutColoniesItSaysHowToReadThem() throws Exception {
        open();

        until(() -> texts().stream().anyMatch(text -> text.contains("Run Update &gt; Planetary Colonies")));
    }

    @Test
    void aCharacterAddedBeforeIsNamed() throws Exception {
        new CharacterDao(database).upsert(PILOT + 1, "Old Alt", List.of(), "b");
        colonies.replaceForCharacter(PILOT, List.of(colony(1, "Uedama III", 72)));

        open();

        until(() -> texts().contains("Add Old Alt again in File > Characters... to read this character's colonies."));
    }

    @Test
    void theColoniesOfOneCharacterCanBeShown() throws Exception {
        new CharacterDao(database).upsert(PILOT + 1, "Second", List.of(OAuthConfig.PLANETS_SCOPE), "b");
        colonies.replaceForCharacter(PILOT, List.of(colony(1, "Uedama III", 72)));
        colonies.replaceForCharacter(PILOT + 1, List.of(colony(2, "Uedama IV", 3)));
        open();
        until(() -> planets().size() == 2);

        SwingUtilities.invokeAndWait(() -> all(panel, CharacterCombo.class).getFirst().setSelectedItem("Pilot"));

        assertEquals(Arrays.asList("Uedama III"), planets());
    }
}
