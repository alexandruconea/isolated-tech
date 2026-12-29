package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.service.PlanetTemplateFolder;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.base.SharedClipboard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

import static com.evefarm.service.PlanetTemplateFixtures.COOLANT;
import static com.evefarm.service.PlanetTemplateFixtures.WATER;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class PlanetTemplateImportTest {

    private static final int REPLACE = 0;
    private static final int KEEP_BOTH = 1;
    private static final int SKIP = 2;
    private static final int CLOSED = -1;

    @TempDir
    private Path disk;
    private final AppContext context = SavedPlanets.open();
    private final PlanetTemplateFolder folder = context.planetTemplateService.folder();
    private final List<String> done = new ArrayList<>();
    private Path eve;
    private Path shared;
    private PlanetTemplateImport importing;

    @BeforeEach
    void setUp() throws IOException {
        eve = Files.createDirectory(disk.resolve("eve"));
        shared = Files.createDirectory(disk.resolve("shared"));
        folder.choose(eve);
        importing = new PlanetTemplateImport(null, folder, (what, file) -> done.add(what + " " + file));
    }

    private Map<String, String> files() throws IOException {
        try (Stream<Path> files = Files.list(eve)) {
            Map<String, String> found = new TreeMap<>();
            for (Path file : files.toList()) {
                found.put(file.getFileName().toString(), Files.readString(file));
            }
            return found;
        }
    }

    private void untilDone(Answers answers, int messages) throws Exception {
        Parts.until(() -> !done.isEmpty() || answers.said().size() >= messages, () -> done + " " + answers.said());
    }

    private void copied(String text) {
        SharedClipboard clipboard = new SharedClipboard(0);
        clipboard.setContents(new StringSelection(text), null);
        runInTheWindow(() -> importing.paste(clipboard));
    }

    @Test
    void theChosenFilesAreCopiedIntoTheFolderOfTheGame() throws Exception {
        Files.writeString(shared.resolve("Coolant.json"), COOLANT);
        Files.writeString(shared.resolve("Water.json"), WATER);
        Files.writeString(shared.resolve("package.json"), "{}");
        try (Answers answers = new Answers().then(List.of(shared))) {
            runInTheWindow(importing::chooseFiles);
            untilDone(answers, 1);

            assertEquals(List.of("Added 2 templates, left out 1 file that isn't a template. Coolant.json"), done);
            assertEquals(Map.of("Coolant.json", COOLANT, "Water.json", WATER), files());

            done.clear();
            answers.then(List.of(shared.resolve("Water.json")));
            runInTheWindow(importing::chooseFiles);
            untilDone(answers, 1);
            assertEquals(List.of("1 template was already there. Water.json"), done);

            done.clear();
            answers.then(List.of());
            runInTheWindow(importing::chooseFiles);
            assertEquals(List.of(), answers.said());
        }
    }

    private void another(int answer, String told, Map<String, String> expected) throws Exception {
        Files.writeString(eve.resolve("Water.json"), COOLANT);
        Files.writeString(shared.resolve("Water.json"), WATER);
        Files.writeString(shared.resolve("New.json"), WATER);
        try (Answers answers = new Answers().then(List.of(shared), answer)) {
            runInTheWindow(importing::chooseFiles);
            untilDone(answers, answer == CLOSED ? 1 : 2);

            assertEquals(told == null ? List.of() : List.of(told), done);
            assertEquals(List.of("""
                    A different template with this name is already there:

                    Water

                    Replacing can't be undone."""), answers.said());
        }
        assertEquals(expected, files());
    }

    @Test
    void anotherTemplateWithTheSameNameIsReplacedOnlyWhenAsked() throws Exception {
        another(REPLACE, "Added 1 template, replaced 1. New.json", Map.of("Water.json", WATER, "New.json", WATER));
    }

    @Test
    void bothCanBeKept() throws Exception {
        another(KEEP_BOTH, "Added 2 templates. New.json",
                Map.of("Water.json", COOLANT, "Water (2).json", WATER, "New.json", WATER));
    }

    @Test
    void orOnlyTheNewOnesAreTaken() throws Exception {
        another(SKIP, "Added 1 template, skipped 1. New.json", Map.of("Water.json", COOLANT, "New.json", WATER));
    }

    @Test
    void closingTheQuestionChangesNothing() throws Exception {
        another(CLOSED, null, Map.of("Water.json", COOLANT));
    }

    @Test
    void aCopiedTemplateIsSavedUnderItsName() throws Exception {
        try (Answers answers = new Answers()) {
            copied(WATER);
            untilDone(answers, 1);
            assertEquals(List.of("Added 1 template. Water for two.json"), done);
            assertEquals(Map.of("Water for two.json", WATER.strip()), files());
        }
    }

    @Test
    void anythingElseThatWasCopiedIsRefused() throws Exception {
        try (Answers answers = new Answers()) {
            copied("Tritanium 100");
            untilDone(answers, 1);
            assertTrue(answers.said().getFirst().startsWith("There is no template of a planetary colony in it."));

            SharedClipboard picture = new SharedClipboard(0);
            picture.setContents(new Transferable() {
                @Override
                public DataFlavor[] getTransferDataFlavors() {
                    return new DataFlavor[]{DataFlavor.imageFlavor};
                }

                @Override
                public boolean isDataFlavorSupported(DataFlavor flavor) {
                    return DataFlavor.imageFlavor.equals(flavor);
                }

                @Override
                public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                    throw new UnsupportedFlavorException(flavor);
                }
            }, null);
            runInTheWindow(() -> importing.paste(picture));
            runInTheWindow(() -> importing.paste(new SharedClipboard(1)));
            assertEquals(List.of("What you copied isn't a template.", "Couldn't read what you copied. Try again."),
                    answers.said().subList(1, 3));
        }
        assertEquals(Map.of(), files());
        assertEquals(List.of(), done);
    }

    @Test
    void aDamagedFileIsTold() throws Exception {
        Path broken = Files.writeString(shared.resolve("broken.zip"), "not a zip");
        try (Answers answers = new Answers().then(List.of(broken))) {
            runInTheWindow(importing::chooseFiles);
            untilDone(answers, 1);
            assertTrue(answers.said().getFirst().contains("the templates"), () -> answers.said().toString());
        }
    }

    @Test
    void theFolderIsAskedForWhenItIsNotFound() throws Exception {
        boolean[] known = new boolean[1];
        PlanetTemplateFolder unknown = mock(PlanetTemplateFolder.class, call -> switch (call.getMethod().getName()) {
            case "find" -> known[0] ? folder.find() : Optional.empty();
            case "choose" -> {
                known[0] = eve.equals(call.getArgument(0));
                yield null;
            }
            default -> call.getMethod().invoke(folder, call.getArguments());
        });
        importing = new PlanetTemplateImport(null, unknown, (what, shown) -> done.add(what));
        try (Answers answers = new Answers().then("cancelled")) {
            copied(WATER);
            Parts.until(() -> answers.left() == 0, answers::said);
            assertEquals(Map.of(), files());

            answers.then(eve);
            copied(WATER);
            untilDone(answers, 1);
            assertEquals(List.of("Added 1 template."), done);
            assertEquals(Map.of("Water for two.json", WATER.strip()), files());
        }
    }

    @Test
    void whatCannotBeWrittenIsTold() throws Exception {
        Path file = Files.writeString(disk.resolve("not a folder"), "x");
        PlanetTemplateFolder blocked = mock(PlanetTemplateFolder.class, call -> switch (call.getMethod().getName()) {
            case "find" -> Optional.of(file);
            case "add" -> throw new UncheckedIOException("The template folder can't be written: here",
                    new IOException());
            default -> call.getMethod().invoke(folder, call.getArguments());
        });
        importing = new PlanetTemplateImport(null, blocked, (what, shown) -> done.add(what));
        try (Answers answers = new Answers()) {
            copied(WATER);
            untilDone(answers, 1);
            assertEquals(List.of("Couldn't save the templates: The template folder can't be written: here"),
                    answers.said());
            assertEquals(List.of(), done);
        }
    }

    @Test
    void manyNamesAreShortened() {
        List<Stored> many = Stream.of("a", "b", "c", "d", "e", "f", "g", "h")
                .map(name -> new Stored(name + ".json", "", null)).toList();

        assertEquals("""
                8 different templates with these names are already there:

                a
                b
                c
                d
                e
                f
                and 2 more

                Replacing can't be undone.""", PlanetTemplateImport.question(many));
    }

    @Test
    void whatHappenedIsToldInOneSentence() {
        assertEquals("Nothing was imported.", PlanetTemplateImport.describe(0, 0, 0, 0, 0));
        assertEquals("Added 3 templates, replaced 2, skipped 1, 4 were already there, left out 5 files that aren't "
                + "templates.", PlanetTemplateImport.describe(3, 2, 1, 4, 5));
        assertEquals("2 templates were already there.", PlanetTemplateImport.describe(0, 0, 0, 2, 0));
        assertEquals("Skipped 1, 1 template was already there.", PlanetTemplateImport.describe(0, 0, 1, 1, 0));
    }
}
