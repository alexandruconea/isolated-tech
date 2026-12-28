package com.evefarm.ui;

import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TextReportSaverTest {

    private final List<Boolean> busy = new CopyOnWriteArrayList<>();

    private void save(Supplier<List<String>> lines) throws Exception {
        inTheWindow(() -> {
            TextReportSaver.save(null, "Save Spawns", "spawns.txt", lines, busy::add);
            return null;
        });
        Parts.until(() -> busy.equals(List.of(true, false)), busy::toString);
    }

    @Test
    void theLinesAreSavedWhereItWasChosen(@TempDir Path folder) throws Exception {
        Path report = folder.resolve("mine.txt");
        try (Answers answers = new Answers().then(folder.resolve("mine"))) {
            save(() -> List.of("Dread Guristas  2", "Jita — 1"));

            assertEquals(List.of("Report saved to:\n" + report), answers.said());
        }
        assertEquals(List.of("Dread Guristas  2", "Jita — 1"), Files.readAllLines(report));
    }

    @Test
    void aReportThatCannotBeSavedIsTold(@TempDir Path folder) throws Exception {
        try (Answers answers = new Answers().then(folder.resolve("not there").resolve("mine.txt"));
             LogLines log = new LogLines(TextReportSaver.class.getName())) {
            save(() -> {
                throw new IllegalStateException("No spawns were seen");
            });

            assertEquals(List.of("Couldn't save the report: No spawns were seen"), answers.said());
            assertEquals(1, log.all().size());
        }
        assertFalse(Files.exists(folder.resolve("not there")));
    }
}
