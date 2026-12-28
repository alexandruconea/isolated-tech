package com.evefarm.ui.base;

import com.evefarm.util.LogLines;
import com.evefarm.util.Threads;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

class BackgroundSaverTest {

    private final CountDownLatch databaseIsFree = new CountDownLatch(1);
    private final List<String> done = new CopyOnWriteArrayList<>();

    @AfterEach
    void letTheSavesGo() {
        databaseIsFree.countDown();
        BackgroundSaver.finish();
    }

    private void saveOnceFree(String what) {
        BackgroundSaver.save(null, "Save", "save " + what, () -> {
            try {
                assertTrue(databaseIsFree.await(10, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            done.add(what);
        }, () -> done.add(what + " is told, in the window: " + SwingUtilities.isEventDispatchThread()));
    }

    @Test
    void theWindowDoesNotWaitAndTheSavesKeepTheirOrder() throws Exception {
        inTheWindow(() -> {
            saveOnceFree("one");
            saveOnceFree("two");
            return null;
        });
        assertEquals(List.of(), done);

        databaseIsFree.countDown();
        BackgroundSaver.finish();

        SwingUtilities.invokeAndWait(() -> {
        });
        assertTrue(done.indexOf("one") < done.indexOf("two"), done::toString);
        assertEquals(List.of("one", "one is told, in the window: true", "two", "two is told, in the window: true"),
                done.stream().sorted().toList());
    }

    @Test
    void whatIsReadAfterASaveWaitsForIt() throws Exception {
        List<List<String>> read = new CopyOnWriteArrayList<>();
        inTheWindow(() -> {
            saveOnceFree("one");
            BackgroundLoader.load(() -> List.copyOf(done), read::add, "what was saved", failure -> {
            });
            return null;
        });
        Thread.sleep(200);
        assertEquals(List.of(), read);

        databaseIsFree.countDown();

        Parts.until(() -> !read.isEmpty(), done::toString);
        assertTrue(read.getFirst().contains("one"), read::toString);
    }

    @Test
    void aSaveThatFailsIsToldAndTheNextOneIsStillDone() throws Exception {
        List<Object> told = new ArrayList<>();
        try (LogLines log = new LogLines(BackgroundSaver.class.getName())) {
            SwingUtilities.invokeAndWait(() -> {
                MockedStatic<JOptionPane> dialogs = mockStatic(JOptionPane.class, call -> {
                    told.addAll(Arrays.asList(call.getArguments()).subList(1, 3));
                    return null;
                });
                BackgroundSaver.save(null, "Delete Run", "delete the run", () -> {
                    throw new IllegalStateException("the disk is full");
                }, () -> done.add("deleted"), () -> done.add("not deleted"));
                databaseIsFree.countDown();
                saveOnceFree("two");
                BackgroundSaver.save(null, "", "nothing", () -> {
                }, dialogs::close);
            });
            BackgroundSaver.finish();
            SwingUtilities.invokeAndWait(() -> {
            });

            assertEquals(List.of("Couldn't delete the run: the disk is full", "Delete Run"), told);
            assertTrue(done.contains("not deleted") && done.contains("two"), done::toString);
            assertFalse(done.contains("deleted"));
            assertEquals(List.of("WARNING: Couldn't delete the run"), log.all());
        }
    }

    @Test
    void closingTheAppWaitsForTheLastSave() throws Exception {
        saveOnceFree("one");
        Thread closing = Threads.start("closing", BackgroundSaver::finish);
        assertFalse(closing.join(Duration.ofMillis(200)), "it doesn't wait");

        databaseIsFree.countDown();

        assertTrue(closing.join(Duration.ofSeconds(10)));
        assertTrue(done.contains("one"));
    }
}
