package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PriceMode;
import com.evefarm.service.PriceService;
import com.evefarm.ui.base.Answers;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.scale.LargeScreen;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import com.evefarm.util.AppPaths;
import com.evefarm.util.Browser;
import com.evefarm.util.LogLines;
import com.evefarm.util.TokenCipher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;

import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JPasswordField;
import javax.swing.JSlider;
import javax.swing.JTextField;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.util.List;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;

class SettingsDialogTest {

    private SettingsDao settings;
    private SettingsDialog dialog;
    private MockedStatic<TokenCipher> cipher;
    private MockedStatic<UiSounds> sounds;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
    }

    @Test
    void windowsAlsoOffersTheClassicLookAndTheLightThemeComesFirst() {
        assertEquals(List.of("Light", "Dark", "EVE", "New Eden", "Adwaita", "Denk", "Windows Classic"),
                List.of(SettingsDialog.themeNames(true)));
        assertEquals(SettingsDialog.themeNames(true).length, SettingsDialog.themeKeys(true).size());
        assertEquals(SettingsDao.DEFAULT_LAF_THEME, SettingsDialog.themeKeys(true).getFirst());
        assertEquals(SettingsDao.WINDOWS_CLASSIC_THEME, SettingsDialog.themeKeys(true).getLast());
    }

    @Test
    void aSavedSecretThatCantBeReadNowIsKeptWhenNothingNewIsTyped() {
        assertEquals("keyring:abc", SettingsDialog.toStore("", "keyring:abc"));
        assertEquals("", SettingsDialog.toStore("", null), "an emptied field clears the secret");
    }

    @Test
    void linuxHasNoWindowsClassic() {
        assertEquals(SettingsDialog.themeNames(false).length, SettingsDialog.themeKeys(false).size());
        assertFalse(SettingsDialog.themeKeys(false).contains(SettingsDao.WINDOWS_CLASSIC_THEME));
    }

    private Void open() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        cipher = mockStatic(TokenCipher.class);
        cipher.when(() -> TokenCipher.encrypt(any())).thenAnswer(call -> "sealed:" + call.getArgument(0));
        cipher.when(() -> TokenCipher.decrypt(any())).thenAnswer(call -> opened(call.getArgument(0)));
        sounds = mockStatic(UiSounds.class);
        dialog = new SettingsDialog(null, settings, new AppScale(settings));
        return null;
    }

    private static String opened(String stored) {
        if (stored.startsWith("keyring:")) {
            throw new IllegalStateException("The keyring is locked");
        }
        return stored.replace("sealed:", "");
    }

    private Void close() {
        dialog.dispose();
        cipher.close();
        sounds.close();
        return null;
    }

    @AfterEach
    void tearDown() {
        if (cipher != null) {
            inTheWindow(this::close);
        }
    }

    private void press(String button) {
        inTheWindow(() -> {
            Parts.button(dialog, button).doClick();
            return null;
        });
    }

    private JComboBox<?> choice(int index) {
        return Parts.all(dialog, JComboBox.class).get(index);
    }

    private JPasswordField secret(int index) {
        return Parts.all(dialog, JPasswordField.class).get(index);
    }

    private JTextField folder(int index) {
        return Parts.all(dialog, JTextField.class).stream()
                .filter(field -> !(field instanceof JPasswordField)).toList().get(index);
    }

    private String saved(String key) {
        return settings.get(key).orElse(null);
    }

    @Test
    void whatIsChosenIsSavedAndShownAgain(@TempDir Path gamelogs) {
        try (Answers answers = new Answers()) {
            inTheWindow(this::open);
            inTheWindow(() -> {
                choice(0).setSelectedItem("New Eden");
                choice(2).setSelectedIndex(2);
                choice(3).setSelectedItem(PriceMode.BUY_MAX);
                secret(0).setText(" janice ");
                secret(1).setText("long enough");
                secret(2).setText("long enough");
                folder(0).setText(gamelogs.toString());
                folder(1).setText(" D:/copies ");
                Parts.button(dialog, "Market orders that are outbid").doClick();
                Parts.button(dialog, "Check for new versions automatically").doClick();
                Parts.button(dialog, "Play a sound when the mouse moves over or clicks a button").doClick();
                Parts.all(dialog, JSlider.class).getFirst().setValue(35);
                return null;
            });

            press("Save");

            assertFalse(dialog.isDisplayable());
            assertTrue(answers.said().getFirst().startsWith("Saved. Restart Isolated Tech for theme changes"));
        }
        assertEquals("new-eden", saved(SettingsDao.LAF_THEME));
        assertEquals(PriceService.PROVIDER_JANICE, saved(SettingsDao.PRICE_PROVIDER));
        assertEquals("BUY_MAX", saved(SettingsDao.DEFAULT_PRICE_MODE));
        assertEquals("sealed:janice", saved(SettingsDao.JANICE_API_KEY));
        assertEquals("sealed:long enough", saved(SettingsDao.BACKUP_PASSWORD));
        assertEquals(gamelogs.toString(), saved(SettingsDao.GAMELOG_DIRECTORY));
        assertEquals("D:/copies", saved(SettingsDao.BACKUP_COPY_DIRECTORY));
        assertEquals("false", saved(SettingsDao.NOTIFY_OUTBID_ORDERS));
        assertEquals("true", saved(SettingsDao.NOTIFY_INDUSTRY_JOBS));
        assertEquals("false", saved(SettingsDao.UPDATE_AUTO_CHECK));
        inTheWindow(() -> {
            sounds.verify(() -> UiSounds.apply(true, 35));
            close();
            return open();
        });

        assertEquals("New Eden", choice(0).getSelectedItem());
        assertEquals(2, choice(2).getSelectedIndex());
        assertEquals(PriceMode.BUY_MAX, choice(3).getSelectedItem());
        assertEquals("janice", new String(secret(0).getPassword()));
        assertEquals("long enough", new String(secret(2).getPassword()));
        assertEquals(gamelogs.toString(), folder(0).getText());
        assertEquals("D:/copies", folder(1).getText());
        assertFalse(Parts.button(dialog, "Market orders that are outbid").isSelected());
        assertFalse(Parts.button(dialog, "Check for new versions automatically").isSelected());
        assertEquals(35, Parts.all(dialog, JSlider.class).getFirst().getValue());
    }

    @ParameterizedTest
    @CsvSource({"long enough, long enouhg", "short, short"})
    void aBackupPasswordTypedWrongOrTooShortIsNotSaved(String typed, String repeated) {
        inTheWindow(this::open);
        inTheWindow(() -> {
            choice(0).setSelectedItem("Dark");
            secret(1).setText(typed);
            secret(2).setText(repeated);
            return null;
        });

        press("Save");

        assertTrue(dialog.isDisplayable(), "it can be typed again");
        assertNull(saved(SettingsDao.BACKUP_PASSWORD));
        assertNull(saved(SettingsDao.LAF_THEME), "nothing else is saved either");
    }

    @Test
    void secretsThatCannotBeReadNowAreKeptWhenOtherThingsAreSaved() {
        settings.set(SettingsDao.JANICE_API_KEY, "keyring:key");
        settings.set(SettingsDao.BACKUP_PASSWORD, "keyring:password");
        try (Answers answers = new Answers(); LogLines log = new LogLines(SettingsDialog.class.getName())) {
            inTheWindow(this::open);
            assertEquals(2, log.all().size(), () -> log.all().toString());
            assertEquals("", new String(secret(0).getPassword()));

            press("Save");

            assertEquals(1, answers.said().size());
        }
        assertEquals("keyring:key", saved(SettingsDao.JANICE_API_KEY));
        assertEquals("keyring:password", saved(SettingsDao.BACKUP_PASSWORD));
    }

    @Test
    void aSecretThatCannotBeProtectedIsToldAndNothingIsSaved() {
        try (Answers answers = new Answers()) {
            inTheWindow(this::open);
            inTheWindow(() -> {
                cipher.when(() -> TokenCipher.encrypt("janice")).thenThrow(new IllegalStateException("No keyring"));
                cipher.when(() -> TokenCipher.encrypt("long enough"))
                        .thenThrow(new IllegalStateException("No keyring"));
                choice(2).setSelectedIndex(2);
                secret(0).setText("janice");
                return null;
            });
            press("Save");
            inTheWindow(() -> {
                secret(0).setText("");
                secret(1).setText("long enough");
                secret(2).setText("long enough");
                return null;
            });
            press("Save");

            assertEquals(List.of("The Janice API key couldn't be saved:\nNo keyring",
                    "The backup password couldn't be saved:\nNo keyring"), answers.said());
        }
        assertTrue(dialog.isDisplayable());
        assertNull(saved(SettingsDao.PRICE_PROVIDER));
    }

    @Test
    void theFolderEveUsesByItselfIsNotSavedAsAChoice() {
        try (Answers ignored = new Answers()) {
            inTheWindow(this::open);
            assertEquals(AppPaths.defaultGameLogDirectory().toString(), folder(0).getText());

            press("Save");
        }
        assertEquals("", saved(SettingsDao.GAMELOG_DIRECTORY), "it is looked for again at every start");
    }

    @Test
    void theFoldersCanBeChosenFromTheDisk(@TempDir Path chosen) {
        try (Answers answers = new Answers().then(chosen, chosen, "nothing")) {
            inTheWindow(this::open);
            inTheWindow(() -> {
                for (AbstractButton button : Parts.all(dialog, AbstractButton.class)) {
                    if ("Browse...".equals(button.getText())) {
                        button.doClick();
                    }
                }
                return null;
            });
            press("Browse...");

            assertEquals(0, answers.left());
        }
        assertEquals(chosen.toString(), folder(0).getText(), "it stays when the second choice is cancelled");
        assertEquals(chosen.toString(), folder(1).getText());
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void theScaleIsChosenAndTheAppChangesAtOnce() {
        try (Answers answers = new Answers()) {
            LargeScreen.with(this::open);
            assertEquals("100%", choice(1).getSelectedItem());
            inTheWindow(() -> {
                choice(1).setSelectedItem("125%");
                return null;
            });

            press("Save");

            assertEquals(1, answers.said().size());
        }
        assertEquals("125", saved(SettingsDao.APP_SCALE));
        assertEquals(1.25, Scale.factor(), 1e-6);
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void theScaleThatIsShownFollowsTheKeys() {
        LargeScreen.with(this::open);
        ScaledLook.scale(110);
        assertEquals("110%", choice(1).getSelectedItem());
    }

    @Test
    void theClassicLookOfWindowsHasNoScale() {
        try (Answers ignored = new Answers()) {
            inTheWindow(this::open);
            assertFalse(choice(1).isEnabled());

            press("Save");
        }
        assertNull(saved(SettingsDao.APP_SCALE));
    }

    @Test
    void theJaniceKeyIsAskedForOnlyWhenJaniceIsUsed() {
        try (Answers answers = new Answers().then(JOptionPane.NO_OPTION, JOptionPane.YES_OPTION)) {
            inTheWindow(this::open);
            assertFalse(secret(0).isEnabled());
            assertFalse(Parts.button(dialog, "How do I get one?").isEnabled());

            inTheWindow(() -> {
                choice(2).setSelectedIndex(2);
                try (MockedStatic<Browser> browser = mockStatic(Browser.class)) {
                    Parts.button(dialog, "How do I get one?").doClick();
                    browser.verifyNoInteractions();
                    Parts.button(dialog, "How do I get one?").doClick();
                    browser.verify(() -> Browser.open("https://discord.gg/7McHR3r"));
                }
                return null;
            });

            assertTrue(secret(0).isEnabled());
            assertTrue(answers.said().getFirst().contains("every account needs its own personal key"));
        }
    }
}
