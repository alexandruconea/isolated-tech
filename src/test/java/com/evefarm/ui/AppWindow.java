package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.model.AbyssalRun;
import com.evefarm.model.ContractRow;
import com.evefarm.model.EveCharacter;

import javax.swing.JDialog;
import javax.swing.JRootPane;
import java.awt.Window;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static com.evefarm.ui.scale.Scale.px;

public final class AppWindow {

    private static final int OUT_OF_SIGHT = -20_000;
    private static final int ROOM_FOR_ANOTHER_ROW = 34;
    private static final long JITA = 30_000_142;
    private static final Runnable NOTHING = () -> {
    };

    private final AppContext app;
    private final MainFrame frame;

    public AppWindow(AppContext app) {
        this.app = app;
        frame = new MainFrame(app);
        frame.dispose();
        frame.setType(Window.Type.UTILITY);
        frame.setFocusableWindowState(false);
        frame.setAutoRequestFocus(false);
        frame.setLocation(OUT_OF_SIGHT, OUT_OF_SIGHT);
        frame.setVisible(true);
    }

    public JRootPane content() {
        return frame.getRootPane();
    }

    public void resize(int width, int height) {
        frame.setSize(width, height);
        frame.validate();
    }

    public void open(String page) {
        String[] keys = page.split("/");
        call(pages(), "open", keys[0], keys[keys.length - 1]);
    }

    public JDialog dialog(String name) {
        JDialog dialog = make(name);
        if (!dialog.isDisplayable()) {
            dialog.pack();
        }
        if (dialog instanceof CharactersDialog) {
            dialog.setSize(dialog.getWidth(), dialog.getHeight() + px(ROOM_FOR_ANOTHER_ROW));
        }
        dialog.validate();
        return dialog;
    }

    private JDialog make(String name) {
        List<EveCharacter> characters = app.characterService.listCharacters();
        return switch (name) {
            case "characters" -> new CharactersDialog(frame, app, NOTHING);
            case "settings" -> new SettingsDialog(frame, app.settingsDao, new AppScale(app.settingsDao));
            case "copy-eve-settings" -> new EveSettingsCopyDialog(frame, app.eveSettingsService,
                    app.entityNameCacheService, characters, characters.getFirst().characterId());
            case "contract" -> new ContractContentsDialog(frame, app.tableServices, app.contractService,
                    app.corporationService, contract("Golem, mission fit"));
            case "alerts" -> new AlertsDialog(frame, app.settingsDao, app.alertService, app.voiceService, true);
            case "abyss-run" -> {
                AbyssalRun latest = app.abyssRunService.runs().getFirst();
                yield new AbyssRunDialog(frame, app, latest, app.abyssRunService.details(latest), NOTHING);
            }
            case "update" -> new UpdateDialog(frame, new DataUpdater(app));
            case "show-tabs" -> new TabVisibilityDialog(frame, app.settingsDao, groupsOfTabs(), NOTHING);
            case "new-pin" -> StarMapPinDialog.forNew(frame, "Jita",
                    new StarMapPins.Pin(JITA, StarMapPins.Tone.RED, ""), pin -> {
                    });
            default -> throw new IllegalArgumentException("There is no window " + name);
        };
    }

    private ContractRow contract(String title) {
        return app.contractService.getContractRows().stream().filter(row -> title.equals(row.title())).findFirst()
                .orElseThrow();
    }

    private List<TabVisibilityDialog.Group> groupsOfTabs() {
        return ((List<?>) call(pages(), "orderedGroups")).stream()
                .map(group -> new TabVisibilityDialog.Group((String) call(group, "key"), (String) call(group, "label"),
                        ((List<?>) call(group, "pages")).stream().map(SubTabs.Page.class::cast)
                                .map(page -> new TabVisibilityDialog.Page(page.key(), page.title())).toList()))
                .toList();
    }

    private Object pages() {
        try {
            Field pages = MainFrame.class.getDeclaredField("pages");
            pages.setAccessible(true);
            return pages.get(frame);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The main window no longer has its pages", e);
        }
    }

    private static Object call(Object of, String name, Object... arguments) {
        try {
            Method method = Arrays.stream(of.getClass().getDeclaredMethods())
                    .filter(each -> each.getName().equals(name) && each.getParameterCount() == arguments.length)
                    .findFirst().orElseThrow(() -> new NoSuchMethodException(name));
            method.setAccessible(true);
            return method.invoke(of, arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Couldn't " + name + " " + Arrays.toString(arguments), e);
        }
    }
}
