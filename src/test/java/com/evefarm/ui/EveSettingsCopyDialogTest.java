package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.EveCharacter;
import com.evefarm.service.EntityNameCacheService;
import com.evefarm.service.EveSettingsService;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;

class EveSettingsCopyDialogTest {

    private static final Map<Long, List<Long>> ACCOUNTS = Map.of(
            30089031L, List.of(2124165849L, 2124195413L),
            32231123L, List.of(2124083817L));
    private static final List<EveCharacter> CHARACTERS = List.of(character(1, "Aurelia Vex"),
            character(2, "Dmitri Kast"));

    @TempDir
    private Path directory;

    private final List<Boolean> readInTheWindow = new CopyOnWriteArrayList<>();
    private Database database;
    private SettingsDao settings;
    private EveSettingsCopyDialog dialog;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (dialog != null) {
            SwingUtilities.invokeAndWait(dialog::dispose);
        }
        database.close();
    }

    private static EveCharacter character(long id, String name) {
        return new EveCharacter(id, name, List.of(), Instant.EPOCH);
    }

    private Path folder(String name, long... characters) throws IOException {
        Path root = directory.resolve(name).resolve("c_eve_sharedcache_tq_tranquility");
        Path profile = Files.createDirectories(root.resolve("settings_Default"));
        for (long character : characters) {
            Files.writeString(profile.resolve("core_char_" + character + ".dat"), "layout");
        }
        return root;
    }

    private void open(Path folder) throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        settings.set(SettingsDao.EVE_SETTINGS_DIRECTORY, folder.toString());
        EveSettingsService service = spy(new EveSettingsService(settings));
        doReturn(Map.of()).when(service).findAccountCharacters();
        doAnswer(call -> {
            readInTheWindow.add(SwingUtilities.isEventDispatchThread());
            return call.callRealMethod();
        }).when(service).scan();
        SwingUtilities.invokeAndWait(() -> dialog = new EveSettingsCopyDialog(null, service,
                mock(EntityNameCacheService.class), CHARACTERS, 1L));
    }

    private String status() {
        return Parts.all(dialog, JTextArea.class).getLast().getText();
    }

    private List<String> choices(int combo) {
        JComboBox<?> box = Parts.all(dialog, JComboBox.class).get(combo);
        return IntStream.range(0, box.getItemCount()).mapToObj(i -> String.valueOf(box.getItemAt(i))).toList();
    }

    private void until(String status) throws Exception {
        Parts.until(() -> status().startsWith(status), this::status);
    }

    @Test
    void theProfilesAreReadWhileTheWindowIsAlreadyOpen() throws Exception {
        open(folder("eve", 1));
        until("Select a source and a target.");

        assertEquals(List.of(false), readInTheWindow);
        assertEquals(List.of("Default"), choices(0));
        assertEquals(List.of("Aurelia Vex (1)"), choices(1));
        assertEquals(List.of("Dmitri Kast (2) - new settings file"), choices(3));
        assertTrue(Parts.button(dialog, "Copy Settings").isEnabled());
    }

    @Test
    void anotherFolderIsRememberedAndItsProfilesAreShown() throws Exception {
        open(folder("eve", 1));
        until("Select a source and a target.");
        Path other = folder("other", 2, 3).toRealPath();

        SwingUtilities.invokeAndWait(() -> dialog.useFolder(other.getParent()));
        Parts.until(() -> choices(1).size() == 2, () -> choices(1));

        assertEquals(List.of(false, false), readInTheWindow);
        assertEquals(List.of("Character #3 (3)", "Dmitri Kast (2)"), choices(1));
        assertEquals(other.toString(), settings.get(SettingsDao.EVE_SETTINGS_DIRECTORY).orElseThrow());
    }

    @Test
    void aFolderWithoutEveSettingsIsRefusedAndTheOneBeforeStays() throws Exception {
        Path folder = folder("eve", 1);
        open(folder);
        until("Select a source and a target.");
        List<Object> said = new CopyOnWriteArrayList<>();
        List<MockedStatic<JOptionPane>> boxes = new ArrayList<>();
        SwingUtilities.invokeAndWait(() -> {
            MockedStatic<JOptionPane> box = mockStatic(JOptionPane.class);
            box.when(() -> JOptionPane.showMessageDialog(any(), any(), any(), anyInt()))
                    .thenAnswer(call -> said.add(call.getArgument(1)));
            boxes.add(box);
            dialog.useFolder(directory);
        });
        try {
            Parts.until(() -> !said.isEmpty(), this::status);
        } finally {
            SwingUtilities.invokeAndWait(() -> boxes.getFirst().close());
        }

        assertEquals(List.of("The selected folder does not contain an EVE Tranquility settings profile."), said);
        assertEquals(List.of("Aurelia Vex (1)"), choices(1));
        assertEquals(folder.toString(), settings.get(SettingsDao.EVE_SETTINGS_DIRECTORY).orElseThrow());
        Parts.until(() -> Parts.button(dialog, "Copy Settings").isEnabled(), this::status);
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void theAccountsAndTheHintCanBeReadAtEveryScale() throws Exception {
        Path root = folder("eve", 1, 2);
        for (long account : ACCOUNTS.keySet()) {
            Files.writeString(root.resolve("settings_Default/core_user_" + account + ".dat"), "keys");
        }
        open(root);
        until("Select a source and a target.");
        Dimension before = inTheWindow(dialog::getSize);
        assertReadable();

        for (int percent : AppScale.choices()) {
            ScaledLook.scale(percent);
            assertReadable();
        }
        ScaledLook.scale(100);
        assertReadable();
        assertEquals(before, inTheWindow(dialog::getSize));
    }

    private void assertReadable() {
        List<JComboBox> boxes = Parts.all(dialog, JComboBox.class);
        for (JComboBox<?> accounts : List.of(boxes.get(4), boxes.get(5))) {
            int needs = inTheWindow(() -> accounts.getUI().getPreferredSize(accounts)).width;
            assertEquals(ACCOUNTS.size(), accounts.getItemCount());
            assertTrue(accounts.getWidth() >= needs, () -> accounts.getWidth() + " of " + needs);
        }
        JTextArea hint = Parts.all(dialog, JTextArea.class).getFirst();
        assertTrue(hint.getText().startsWith("Keyboard shortcuts are saved per account. Pick"), hint.getText());
        assertTrue(hint.getHeight() >= inTheWindow(hint::getPreferredSize).height);
    }

    @Test
    void withoutProfilesItSaysWhereToLook() throws Exception {
        open(folder("eve"));
        until("No settings_* profiles containing");

        assertTrue(status().contains("Use Browse to select the folder"), status());
        assertEquals(List.of(), choices(0));
        assertFalse(Parts.button(dialog, "Copy Settings").isEnabled());
        assertTrue(Parts.button(dialog, "Rescan").isEnabled());
    }

    @Test
    void aCharactersAccountIsFoundFromTheLauncherLogs() {
        assertEquals(30089031L, EveSettingsCopyDialog.accountOf(ACCOUNTS, 2124195413L));
        assertEquals(32231123L, EveSettingsCopyDialog.accountOf(ACCOUNTS, 2124083817L));
        assertNull(EveSettingsCopyDialog.accountOf(ACCOUNTS, 99L));
    }
}
