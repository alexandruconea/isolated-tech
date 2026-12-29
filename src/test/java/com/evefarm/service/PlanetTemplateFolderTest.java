package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.service.PlanetTemplateFolder.Found;
import com.evefarm.service.PlanetTemplateFolder.Import;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.evefarm.service.PlanetTemplateFixtures.COOLANT;
import static com.evefarm.service.PlanetTemplateFixtures.WATER;
import static com.evefarm.service.PlanetTemplateFixtures.stored;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanetTemplateFolderTest {

    @TempDir
    private Path disk;
    private final Database database = new Database(":memory:");
    private SettingsDao settings;
    private PlanetTemplateFolder folder;
    private Path eve;

    @BeforeEach
    void setUp() throws IOException {
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        folder = new PlanetTemplateFolder(settings);
        eve = Files.createDirectory(disk.resolve("game"));
        folder.choose(eve);
    }

    @AfterEach
    void close() {
        database.close();
    }

    private Map<String, String> files() throws IOException {
        try (Stream<Path> files = Files.list(eve)) {
            return files.collect(Collectors.toMap(file -> file.getFileName().toString(), file -> {
                try {
                    return Files.readString(file);
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
            }, (one, other) -> one, TreeMap::new));
        }
    }

    private static List<String> names(List<Stored> templates) {
        return templates.stream().map(Stored::fileName).toList();
    }

    @Test
    void theFolderBesideTheGameLogsIsFoundEvenBeforeEveMakesIt() throws IOException {
        settings.set(SettingsDao.PLANET_TEMPLATE_DIRECTORY, "");
        Path documents = Files.createDirectories(disk.resolve("Documents").resolve("EVE"));
        Path logs = Files.createDirectories(documents.resolve("logs").resolve("Gamelogs"));
        settings.set(SettingsDao.GAMELOG_DIRECTORY, logs.toString());

        Path expected = documents.resolve(PlanetTemplateFolder.NAME);
        assertEquals(Optional.of(expected), folder.find());
        assertEquals(new Found(List.of(), 0), folder.list());

        folder.add(List.of(stored("Coolant.json", COOLANT)));
        assertEquals(COOLANT, Files.readString(expected.resolve("Coolant.json")));
    }

    @Test
    void theFolderInsideTheChosenOneIsTaken() throws IOException {
        Path inside = Files.createDirectory(disk.resolve(PlanetTemplateFolder.NAME));
        folder.choose(disk);
        assertEquals(Optional.of(inside), folder.find());

        folder.choose(eve);
        assertEquals(Optional.of(eve), folder.find());
    }

    @Test
    void theTemplatesAreListedByNameAndTheRestIsCounted() throws IOException {
        Files.writeString(eve.resolve("water.json"), "\uFEFF" + WATER);
        Files.writeString(eve.resolve("Coolant.JSON"), COOLANT);
        Files.writeString(eve.resolve("settings.json"), "{}");
        Files.writeString(eve.resolve("notes.txt"), COOLANT);
        Files.createDirectory(eve.resolve("folder.json"));

        Found found = folder.list();

        assertEquals(List.of("Coolant.json", "water.json"), names(found.templates()));
        assertEquals(List.of("Coolant", "water"), found.templates().stream().map(Stored::name).toList());
        assertEquals(WATER, found.templates().getLast().json());
        assertEquals(1, found.others());
    }

    @Test
    void filesZipsAndFoldersAreRead() throws IOException {
        Path one = Files.writeString(disk.resolve("one.json"), COOLANT);
        Path deep = Files.createDirectories(disk.resolve("shared").resolve("Coolant").resolve("deeper"));
        Files.writeString(deep.resolve("two.json"), WATER);
        Files.writeString(deep.resolve("readme.md"), "read me");
        Files.writeString(deep.resolve("package.json"), "{}");
        Path zip = disk.resolve("pack.ZIP");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (Map.Entry<String, String> file : new TreeMap<>(Map.of("a/../../three.json", COOLANT,
                    "b/one.json", WATER, "c/one.json", COOLANT, "__MACOSX/._three.json", "x", "d/", "")).entrySet()) {
                out.putNextEntry(new ZipEntry(file.getKey()));
                out.write(file.getValue().getBytes(StandardCharsets.UTF_8));
            }
        }

        Found found = folder.read(List.of(one, disk.resolve("shared"), zip));

        assertEquals(List.of("one (2).json", "one.json", "three.json", "two.json"),
                names(found.templates()).stream().sorted().toList());
        assertEquals(1, found.others());
        assertEquals(Map.of(), files(), "nothing is written yet");
    }

    @Test
    void aDamagedZipIsToldApartFromAnEmptyOne() throws IOException {
        Path damaged = Files.writeString(disk.resolve("broken.zip"), "not a zip");

        assertThrows(IllegalStateException.class, () -> folder.read(List.of(damaged)));
        assertThrows(IllegalStateException.class, () -> folder.read(List.of(disk.resolve("gone.json"))));
    }

    @Test
    void aFileThatIsTooLargeIsNotRead() throws IOException {
        Path large = Files.writeString(disk.resolve("large.json"),
                COOLANT + " ".repeat(PlanetTemplateFolder.LARGEST_FILE));

        assertEquals(new Found(List.of(), 1), folder.read(List.of(large)));
    }

    @Test
    void aCopiedTemplateIsCalledAsItSays() {
        assertEquals("Two Coolant factories.json", folder.read("  " + COOLANT).orElseThrow().fileName());
        assertEquals("Template.json", folder.read(COOLANT.replace("Two Coolant factories", " ")).orElseThrow()
                .fileName());
        assertEquals(Optional.empty(), folder.read("Tritanium 5"));
    }

    @Test
    void namesAreMadeSafeForEverySystem() {
        assertEquals("a b c.json", PlanetTemplateFolder.fileName("a/b\\\\c"));
        assertEquals("Water P1.json", PlanetTemplateFolder.fileName("\\Water:P1. "));
        assertEquals("Template CON.json", PlanetTemplateFolder.fileName("CON"));
        assertEquals("Template nul.txt.json", PlanetTemplateFolder.fileName("nul.txt"));
        assertEquals("Template.json", PlanetTemplateFolder.fileName(" ?*. "));
        assertEquals(125, PlanetTemplateFolder.fileName("x".repeat(300)).length());
    }

    @Test
    void aNameIsNeverReadAsHtml() {
        assertFalse(stored("<html><b>big.json", COOLANT).name().startsWith("<html>"));
    }

    @Test
    void whatIsThereIsComparedWithWhatComes() throws IOException {
        Files.writeString(eve.resolve("Coolant.json"), COOLANT);
        Files.writeString(eve.resolve("Water.json"), COOLANT);
        Files.writeString(eve.resolve("Mine.json"), "{\"my\": \"own notes\"}");

        Import compared = folder.compare(List.of(stored("coolant.json", COOLANT), stored("WATER.json", WATER),
                stored("mine.json", WATER), stored("New.json", WATER)));

        assertEquals(List.of("New.json"), names(compared.added()));
        assertEquals(List.of("Water.json", "Mine.json"), names(compared.changed()), "with the names they have");
        assertEquals(1, compared.same());
        assertFalse(compared.isEmpty());
        assertTrue(folder.compare(List.of(stored("Coolant.json", COOLANT))).isEmpty());
    }

    @Test
    void addingNeverTouchesAFileThatIsThere() throws IOException {
        Files.writeString(eve.resolve("water.json"), "mine");

        List<Stored> added = folder.add(List.of(stored("Water.json", WATER), stored("Water.json", COOLANT)));

        assertEquals(List.of("Water (2).json", "Water (3).json"), names(added));
        assertEquals(Map.of("water.json", "mine", "Water (2).json", WATER, "Water (3).json", COOLANT), files());
    }

    @Test
    void writingReplacesAndLeavesNothingBehind() throws IOException {
        Files.writeString(eve.resolve("Water.json"), "before");

        folder.write(List.of(stored("Water.json", WATER)));

        assertEquals(Map.of("Water.json", WATER), files());
    }

    @Test
    void withoutAFolderNothingIsWritten() {
        SettingsDao none = mock(SettingsDao.class);
        when(none.getOrDefault(any(), any())).thenReturn("");
        PlanetTemplateFolder nowhere = new PlanetTemplateFolder(none);

        assertEquals(Optional.empty(), nowhere.find());
        assertEquals(new Found(List.of(), 0), nowhere.list());
        assertThrows(IllegalStateException.class, () -> nowhere.write(List.of(stored("Water.json", WATER))));
    }
}
