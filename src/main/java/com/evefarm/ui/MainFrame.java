package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;
import com.evefarm.util.AppInfo;
import com.evefarm.util.AppPaths;
import com.evefarm.util.Browser;
import com.evefarm.util.Text;
import com.evefarm.util.Threads;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.Box;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class MainFrame extends JFrame {

    private static final Logger LOG = Logger.getLogger(MainFrame.class.getName());

    private final AppContext appContext;
    private final MainTray tray;
    private final MainPages pages;
    private final UpdateChecks updateChecks;
    private final DataUpdater dataUpdater;
    private final BackupRestoreFlow backupRestoreFlow;
    private final AppScale scale;

    public MainFrame(AppContext appContext) {
        this.appContext = appContext;
        tray = new MainTray(this, this::exitApplication);
        pages = new MainPages(this, appContext, tray::showNotification);
        updateChecks = new UpdateChecks(this, appContext.settingsDao, appContext.updateService,
                appContext.updateInstaller, tray::showNotification, this::exitApplication);
        dataUpdater = new DataUpdater(appContext);
        backupRestoreFlow = new BackupRestoreFlow(this, appContext.backupRestoreService, this::allowBackups,
                this::exitApplication);
        scale = new AppScale(appContext.settingsDao);
        initComponents();
        postInit();
    }

    private void postInit() {
        setTitle(AppInfo.NAME + " " + AppInfo.version());
        setIconImages(AppIcon.ofWindows());
        fileMenu.setIcon(FontAwesome.bar("folder"));
        updateMenu.setIcon(FontAwesome.bar("arrows-rotate"));
        optionsMenu.setIcon(FontAwesome.bar("gear"));
        charactersItem.setIcon(FontAwesome.menu("user"));
        updateItem.setIcon(FontAwesome.menu("arrows-rotate"));
        settingsItem.setIcon(FontAwesome.menu("gear"));
        addAlertsItem();
        showTabsItem.setIcon(FontAwesome.menu("eye"));
        backupItem.setIcon(FontAwesome.menu("box-archive"));
        restoreItem.setIcon(FontAwesome.menu("folder-open"));
        exitItem.setIcon(FontAwesome.menu("door-open"));

        pages.open();
        dataUpdater.addFinishedListener(result -> {
            pages.onDataUpdated();
            showUpdateFailures(result);
        });
        restoreWindowState();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                saveWindowState();
                appContext.voiceService.close();
                tray.remove();
            }
        });

        if (appContext.characterService.listCharacters().isEmpty()) {
            SwingUtilities.invokeLater(this::showCharacters);
        }

        fillMenuBar();
        scale.listen();
        updateChecks.start();
        UiSounds.apply("true".equals(appContext.settingsDao.getOrDefault(SettingsDao.UI_SOUNDS, "false")),
                appContext.settingsDao.getInt(SettingsDao.UI_SOUND_VOLUME, UiSounds.DEFAULT_VOLUME));
        setupBeltKillAlerts();
        appContext.notificationService.addListener(notification -> SwingUtilities.invokeLater(
                () -> tray.showNotification(notification.caption(), notification.text())));
        appContext.alertService.addListener(notification -> SwingUtilities.invokeLater(
                () -> tray.showNotification(notification.caption(), notification.text())));
        appContext.alertService.apply();
        appContext.intelService.apply();
        appContext.schedulerService.addSnapshotListener(() -> SwingUtilities.invokeLater(() -> {
            dataUpdater.reloadCooldowns();
            pages.onDataUpdated();
        }));
    }

    public void bringToFront() {
        tray.restoreWindow();
    }

    private void setupBeltKillAlerts() {
        Runnable check = () -> {
            try {
                appContext.beltKillMilestoneService.checkForNewMilestone().ifPresent(milestone ->
                        SwingUtilities.invokeLater(() -> tray.showNotification("Belt hunting milestone",
                                String.format(Locale.US, "Your characters have killed %,d NPCs in asteroid belts.",
                                        milestone))));
            } catch (Exception e) {
                LOG.log(Level.WARNING, "Failed to check the belt kill milestone", e);
            }
        };
        appContext.killService.addLogChangeListener(check);
        Threads.start("belt-kill-milestone", check);
    }

    private void fillMenuBar() {
        JMenu helpMenu = new JMenu("Help");
        helpMenu.setIcon(FontAwesome.bar("circle-question"));
        JMenuItem checkItem = new JMenuItem("Check for Updates...", FontAwesome.menu("arrows-rotate"));
        checkItem.addActionListener(e -> updateChecks.checkNow());
        JMenuItem aboutItem = new JMenuItem("About " + AppInfo.NAME, FontAwesome.menu("file-lines"));
        aboutItem.addActionListener(e -> showAbout());
        helpMenu.add(checkItem);
        helpMenu.add(aboutItem);
        jMenuBar1.remove(updateMenu);
        jMenuBar1.remove(optionsMenu);
        jMenuBar1.add(new BarGap());
        jMenuBar1.add(pages.tabs().strip());
        jMenuBar1.add(new BarGap());
        jMenuBar1.add(updateMenu);
        jMenuBar1.add(optionsMenu);
        jMenuBar1.add(helpMenu);
        jMenuBar1.add(Box.createHorizontalGlue());
        jMenuBar1.add(updateChecks.notice());
        jMenuBar1.add(new UpdateButton(dataUpdater));
        jMenuBar1.setLayout(new TopBarLayout(jMenuBar1, pages.tabs(), updateChecks.notice()));
        getRootPane().putClientProperty(FlatClientProperties.TITLE_BAR_SHOW_TITLE, false);
        getRootPane().putClientProperty(FlatClientProperties.TITLE_BAR_SHOW_ICON, false);
        if (!(UIManager.getLookAndFeel() instanceof FlatLaf)) {
            WindowChrome.install(this, jMenuBar1);
        }
    }

    private void showAbout() {
        Object[] options = {"GitHub Page", "Close"};
        int choice = JOptionPane.showOptionDialog(this,
                AppInfo.NAME + " " + AppInfo.version() + "\n\n"
                        + "Your data: " + AppPaths.appDataDir() + "\n"
                        + "Backups: " + AppPaths.backupDir() + "\n"
                        + "Logs: " + AppPaths.appDataDir().resolve("logs"),
                "About " + AppInfo.NAME, JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null,
                options, options[1]);
        if (choice == 0) {
            try {
                Browser.open(AppInfo.HOME_PAGE);
            } catch (Exception e) {
                LOG.log(Level.INFO, "Couldn't open the GitHub page", e);
            }
        }
    }

    private void restoreWindowState() {
        Integer width = parseIntSetting(SettingsDao.WINDOW_WIDTH);
        Integer height = parseIntSetting(SettingsDao.WINDOW_HEIGHT);
        boolean maximized = "true".equals(appContext.settingsDao.getOrDefault(SettingsDao.WINDOW_MAXIMIZED, "false"));

        if (width != null && height != null) {
            setSize(new Dimension(width, height));
        }
        setLocationRelativeTo(null);
        if (maximized) {
            setExtendedState(JFrame.MAXIMIZED_BOTH);
        }
    }

    private Integer parseIntSetting(String key) {
        try {
            return appContext.settingsDao.get(key).map(Integer::parseInt).orElse(null);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void saveWindowState() {
        boolean maximized = (getExtendedState() & JFrame.MAXIMIZED_BOTH) == JFrame.MAXIMIZED_BOTH;
        appContext.settingsDao.set(SettingsDao.WINDOW_MAXIMIZED, String.valueOf(maximized));
        if (!maximized) {
            appContext.settingsDao.set(SettingsDao.WINDOW_WIDTH, String.valueOf(getWidth()));
            appContext.settingsDao.set(SettingsDao.WINDOW_HEIGHT, String.valueOf(getHeight()));
        }
    }

    private void allowBackups(boolean allowed) {
        backupItem.setEnabled(allowed);
        restoreItem.setEnabled(allowed);
    }

    private JMenuItem charactersItem;
    private JMenuItem exitItem;
    private JMenu fileMenu;
    private JMenuBar jMenuBar1;
    private JSeparator jSeparator1;
    private JMenu optionsMenu;
    private JMenuItem settingsItem;
    private JMenuItem showTabsItem;
    private JSeparator jSeparator2;
    private JMenuItem backupItem;
    private JMenuItem restoreItem;
    private JMenu updateMenu;
    private JMenuItem updateItem;

    private void initComponents() {

        jMenuBar1 = new JMenuBar();
        fileMenu = new JMenu();
        charactersItem = new JMenuItem();
        jSeparator1 = new JSeparator();
        exitItem = new JMenuItem();
        updateMenu = new JMenu();
        updateItem = new JMenuItem();
        optionsMenu = new JMenu();
        settingsItem = new JMenuItem();
        showTabsItem = new JMenuItem();
        jSeparator2 = new JSeparator();
        backupItem = new JMenuItem();
        restoreItem = new JMenuItem();

        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setTitle(AppInfo.NAME);
        Sizes.least(this, AppScale.LEAST_WIDTH, AppScale.LEAST_HEIGHT);

        fileMenu.setText("File");

        charactersItem.setText("Characters...");
        charactersItem.addActionListener(e -> showCharacters());
        fileMenu.add(charactersItem);
        fileMenu.add(jSeparator1);

        exitItem.setText("Exit");
        exitItem.addActionListener(e -> exitApplication());
        fileMenu.add(exitItem);

        jMenuBar1.add(fileMenu);

        updateMenu.setText("Update");

        updateItem.setText("Update...");
        updateItem.addActionListener(e -> showDataUpdate());
        updateMenu.add(updateItem);

        jMenuBar1.add(updateMenu);

        optionsMenu.setText("Options");

        settingsItem.setText("Settings...");
        settingsItem.addActionListener(e -> showSettings());
        optionsMenu.add(settingsItem);

        showTabsItem.setText("Show Tabs...");
        showTabsItem.addActionListener(e -> pages.chooseShown());
        optionsMenu.add(showTabsItem);
        optionsMenu.add(jSeparator2);

        backupItem.setText("Backup Data...");
        backupItem.addActionListener(e -> backupRestoreFlow.backup());
        optionsMenu.add(backupItem);

        restoreItem.setText("Restore Data...");
        restoreItem.addActionListener(e -> backupRestoreFlow.restore());
        optionsMenu.add(restoreItem);

        jMenuBar1.add(optionsMenu);

        setJMenuBar(jMenuBar1);

        Sizes.prefer(pages.tabs().content(), AppScale.LEAST_WIDTH, AppScale.LEAST_HEIGHT);
        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(pages.tabs().content(), BorderLayout.CENTER);
        getContentPane().add(LegalFooter.create(), BorderLayout.SOUTH);

        pack();
    }

    private void showCharacters() {
        CharactersDialog dialog = new CharactersDialog(this, appContext, pages::onCharactersChanged);
        dialog.setVisible(true);
    }

    private void showSettings() {
        SettingsDialog dialog = new SettingsDialog(this, appContext.settingsDao, scale);
        dialog.setVisible(true);
    }

    private void addAlertsItem() {
        JMenuItem alertsItem = new JMenuItem("Alerts...", FontAwesome.menu("triangle-exclamation"));
        alertsItem.addActionListener(e -> new AlertsDialog(this, appContext.settingsDao,
                appContext.alertService, appContext.voiceService,
                appContext.killService.hasGameLogDirectory()).setVisible(true));
        optionsMenu.insert(alertsItem, 1);
    }

    private void exitApplication() {
        dispatchEvent(new WindowEvent(this, WindowEvent.WINDOW_CLOSING));
    }

    private void showDataUpdate() {
        new UpdateDialog(this, dataUpdater).setVisible(true);
    }

    private void showUpdateFailures(DataUpdater.Result result) {
        List<String> failures = result.failures();
        List<String> needLogin = result.needLogin();
        if (failures.isEmpty() && needLogin.isEmpty()) {
            return;
        }
        JPanel panel = new JPanel(Layouts.border(0, 8));
        if (!needLogin.isEmpty()) {
            panel.add(new JLabel("<html><b>Add " + Text.escapeHtml(String.join(", ", needLogin)) + " again.</b><br>"
                    + "Isolated Tech can't use their saved logins here: EVE no longer accepts them, or they come from "
                    + "a backup<br>restored without its backup password. Adding a character again keeps all its "
                    + "history.</html>"), BorderLayout.NORTH);
        }
        if (!failures.isEmpty()) {
            JTextArea text = new JTextArea(String.join("\n", failures));
            TextAreaStyler.scrollable(text);
            JScrollPane scroll = new JScrollPane(text);
            Sizes.prefer(scroll, 520, 180);
            JPanel failed = new JPanel(Layouts.border(0, 8));
            failed.add(new JLabel("<html>These updates failed and weren't counted as done, so you can retry them "
                    + "right away.<br>Details are also in the log (" + AppPaths.appDataDir().resolve("logs")
                    + ").</html>"), BorderLayout.NORTH);
            failed.add(scroll, BorderLayout.CENTER);
            panel.add(failed, BorderLayout.CENTER);
        }
        String title = failures.isEmpty() ? "Add your characters again" : "Some updates failed";
        if (needLogin.isEmpty()) {
            JOptionPane.showMessageDialog(this, panel, title, JOptionPane.WARNING_MESSAGE);
            return;
        }
        Object[] options = {"Add Characters...", "Close"};
        int choice = JOptionPane.showOptionDialog(this, panel, title, JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0) {
            showCharacters();
        }
    }
}
