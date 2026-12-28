package com.evefarm.pictures;

import com.evefarm.AppLook;
import com.evefarm.app.AppContext;
import com.evefarm.auth.AuthService;
import com.evefarm.auth.TokenResponse;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.EveCharacter;
import com.evefarm.ui.AppWindow;
import com.evefarm.ui.base.Parts;

import javax.imageio.ImageIO;
import javax.swing.JDialog;
import javax.swing.JRootPane;
import javax.swing.JTextField;
import javax.swing.UIManager;
import javax.swing.text.PlainDocument;
import java.awt.RenderingHints;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;

final class Photographer {

    private static final String SHOWN_GAME_LOGS = "D:\\Documents\\EVE\\logs\\Gamelogs";
    private static final String SHOWN_EVE_SETTINGS =
            "C:\\Users\\Nyx\\AppData\\Local\\CCP\\EVE\\c_eve_sharedcache_tq_tranquility";

    private final Path home = Path.of(System.getProperty("user.home"));
    private final Path album;

    private Photographer(Path album) {
        this.album = album;
    }

    public static void main(String[] arguments) {
        Workshop.work(() -> {
            Sitting sitting = Sitting.valueOf(arguments[0]);
            Path account = Path.of(arguments[1]);
            new Photographer(Files.createDirectories(Path.of(arguments[2]))).take(sitting, account, arguments[3],
                    Arrays.asList(arguments).subList(4, arguments.length));
        });
    }

    private void take(Sitting sitting, Path account, String theme, List<String> names) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            Workshop.problem("Unexpected error in " + thread.getName());
            error.printStackTrace(System.out);
        });
        AppContext app = open(account);
        List<Long> characters = app.characterService.listCharacters().stream().map(EveCharacter::characterId).sorted()
                .toList();
        for (long character : characters) {
            logIn(app.authService, character);
        }
        Path gameLogs = Files.createDirectories(home.resolve("eve/Gamelogs"));
        Path chatLogs = Files.createDirectories(home.resolve("eve/Chatlogs"));
        if (sitting == Sitting.INTEL) {
            IntelLogs.write(chatLogs);
        }
        app.settingsDao.set(SettingsDao.GAMELOG_DIRECTORY, gameLogs.toString());
        app.settingsDao.set(SettingsDao.EVE_SETTINGS_DIRECTORY, EveFolder.write(home, characters).toString());
        app.settingsDao.set(SettingsDao.LAF_THEME, theme);
        sitting.settings().forEach(app.settingsDao::set);
        sitting.columns().forEach((table, widths) -> {
            app.tableColumnStateDao.save(table, new ArrayList<>(widths.keySet()));
            app.tableColumnStateDao.saveWidths(table, widths);
        });
        AppLook.install(theme);
        AppWindow window = inTheWindow(() -> {
            UIManager.put(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            return new AppWindow(app);
        });
        for (String name : names) {
            if (sitting == Sitting.WINDOWS) {
                takeDialog(window, name);
            } else {
                takePage(window, sitting.scenes().stream().filter(scene -> scene.name().equals(name)).findFirst()
                        .orElseThrow());
            }
        }
    }

    private AppContext open(Path account) throws IOException {
        Path file = home.resolve(".evefarm/evefarm.db");
        Files.createDirectories(file.getParent());
        Files.copy(account, file);
        Database database = new Database(file.toString());
        MigrationRunner.run(database);
        return new AppContext(database);
    }

    private static void logIn(AuthService logins, long character) throws ReflectiveOperationException {
        Method remember = AuthService.class.getDeclaredMethod("remember", long.class, TokenResponse.class);
        remember.setAccessible(true);
        remember.invoke(logins, character, new TokenResponse("made-up", null, Duration.ofDays(1).toSeconds()));
    }

    private void takePage(AppWindow window, Scene scene) throws IOException {
        runInTheWindow(() -> {
            window.resize(scene.width(), scene.height());
            window.open(scene.page());
        });
        Camera.picture(window.content(), scene.name());
        scene.steps().accept(new Hands(window.content(), scene.name()));
        keep(window.content(), scene.name());
    }

    private void takeDialog(AppWindow window, String name) throws IOException {
        JDialog dialog = inTheWindow(() -> window.dialog(name));
        Camera.picture(dialog.getRootPane(), name);
        runInTheWindow(() -> hideOwnFolders(dialog.getRootPane()));
        keep(dialog.getRootPane(), name);
        runInTheWindow(dialog::dispose);
    }

    private void hideOwnFolders(JRootPane shown) {
        Map<String, String> shownInstead = Map.of("Gamelogs", SHOWN_GAME_LOGS,
                "c_eve_sharedcache_tq_tranquility", SHOWN_EVE_SETTINGS);
        for (JTextField field : Parts.all(shown, JTextField.class)) {
            if (field.getText().startsWith(home.toString())) {
                String folder = Path.of(field.getText()).getFileName().toString();
                field.setDocument(new PlainDocument());
                field.setText(shownInstead.get(folder));
                field.setCaretPosition(0);
            }
        }
    }

    private void keep(JRootPane shown, String name) throws IOException {
        ImageIO.write(Camera.picture(shown, name), "png", album.resolve(name + ".png").toFile());
        inTheWindow(() -> CutTexts.in(shown)).forEach(cut -> Workshop.problem(name + ": " + cut));
    }
}
