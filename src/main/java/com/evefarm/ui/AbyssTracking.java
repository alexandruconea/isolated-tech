package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.AbyssFleet;
import com.evefarm.model.AbyssTier;
import com.evefarm.model.AbyssWeather;
import com.evefarm.model.AbyssalRun;
import com.evefarm.model.EveCharacter;
import com.evefarm.service.AbyssRunService.Details;
import com.evefarm.service.AbyssTrackerService;
import com.evefarm.service.AbyssTrackerService.Phase;
import com.evefarm.service.AbyssTrackerService.Status;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.Duration;
import java.time.Instant;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

final class AbyssTracking {

    private static final Logger LOG = Logger.getLogger(AbyssTracking.class.getName());
    private static final long RUN_LIMIT_SECONDS = 20 * 60;
    private static final long WARNING_SECONDS = 5 * 60;
    private static final int SHORTEST_STATUS = 150;

    private final AppContext appContext;
    private final BiConsumer<String, String> notifier;
    private final Component near;
    private final Runnable reloadRuns;
    private final CharacterCombo characterCombo;
    private final JComboBox<AbyssTier> tierCombo = new JComboBox<>(AbyssTier.values());
    private final JComboBox<AbyssWeather> weatherCombo = new JComboBox<>(AbyssWeather.values());
    private final JComboBox<AbyssFleet> fleetCombo = new JComboBox<>(AbyssFleet.values());
    private final JButton trackButton = new JButton();
    private final JCheckBox lootPromptCheck = new JCheckBox("Open the run window after each run");
    private final AbyssCargo cargo;
    private final AbyssVoicePanel voicePanel;
    private final JLabel timerLabel = new JLabel("--:--");
    private final JLabel statusLabel = new ClippedLabel();
    private final Timer clock = new Timer(1000, e -> updateTimer());
    private Status trackerStatus;
    private AbyssRunDialog lootDialog;
    private boolean stoppingByUser;

    AbyssTracking(AppContext appContext, BiConsumer<String, String> notifier, Component near, Runnable reloadRuns) {
        this.appContext = appContext;
        this.notifier = notifier;
        this.near = near;
        this.reloadRuns = reloadRuns;
        characterCombo = new CharacterCombo(appContext.characterService);
        cargo = new AbyssCargo(appContext.abyssLootService, appContext.abyssRunService, appContext.settingsDao,
                notifier, near, new CargoPage());
        voicePanel = new AbyssVoicePanel(appContext);
        restoreChoices();
        listen();
        trackerStatus = appContext.abyssTrackerService.status();
        appContext.abyssTrackerService.addListener(event -> SwingUtilities.invokeLater(() -> onTrackerEvent(event)));
        reloadCharacters();
        clock.start();
    }

    private void restoreChoices() {
        SettingsDao settings = appContext.settingsDao;
        settings.getEnum(SettingsDao.ABYSS_TIER, AbyssTier.class).ifPresent(tierCombo::setSelectedItem);
        settings.getEnum(SettingsDao.ABYSS_WEATHER, AbyssWeather.class).ifPresent(weatherCombo::setSelectedItem);
        settings.getEnum(SettingsDao.ABYSS_FLEET, AbyssFleet.class).ifPresent(fleetCombo::setSelectedItem);
        lootPromptCheck.setSelected("true".equals(settings.getOrDefault(SettingsDao.ABYSS_LOOT_PROMPT, "false")));
    }

    private void listen() {
        characterCombo.addActionListener(e -> updateTrackerUi());
        tierCombo.addActionListener(e -> filamentChanged());
        weatherCombo.addActionListener(e -> filamentChanged());
        fleetCombo.addActionListener(e -> filamentChanged());
        fleetCombo.setToolTipText("The ships that go in on one filament. Every ship uses a filament of its own.");
        lootPromptCheck.addActionListener(e -> appContext.settingsDao.set(SettingsDao.ABYSS_LOOT_PROMPT,
                String.valueOf(lootPromptCheck.isSelected())));
        trackButton.addActionListener(e -> toggleTracking());
    }

    JPanel pane() {
        timerLabel.setFont(timerLabel.getFont().deriveFont(Font.BOLD, timerLabel.getFont().getSize2D() * 1.8f));
        ComboSizing.options(tierCombo);
        ComboSizing.options(weatherCombo);
        ComboSizing.options(fleetCombo);
        JPanel controls = new JPanel(new WrapFlowLayout(0, 6));
        controls.add(WrapFlowLayout.group(new JLabel("Character:"), characterCombo, gap()));
        controls.add(WrapFlowLayout.group(new JLabel("Filament:"), tierCombo, weatherCombo, gap()));
        controls.add(WrapFlowLayout.group(new JLabel("Fleet:"), fleetCombo, gap()));
        controls.add(WrapFlowLayout.group(trackButton, gap()));
        controls.add(WrapFlowLayout.group(lootPromptCheck));

        JPanel statusRows = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.WEST;
        c.insets = new Insets(3, 0, 3, 16);
        addStatusRow(statusRows, c, 0, "Run", timerLabel, statusLabel);
        cargo.addRow(statusRows, c, 1);

        voicePanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, UiColors.separator()),
                BorderFactory.createEmptyBorder(0, 16, 0, 0)));
        JPanel status = new JPanel(new GridBagLayout());
        GridBagConstraints half = new GridBagConstraints();
        half.fill = GridBagConstraints.BOTH;
        half.weighty = 1;
        half.weightx = 1;
        status.add(topAligned(statusRows), half);
        half.weightx = 0;
        status.add(topAligned(voicePanel), half);

        JPanel pane = new JPanel(new BorderLayout(0, 2));
        pane.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiColors.separator()),
                BorderFactory.createEmptyBorder(2, 8, 10, 8)));
        pane.add(controls, BorderLayout.NORTH);
        pane.add(status, BorderLayout.CENTER);
        return pane;
    }

    private static JPanel topAligned(JPanel rows) {
        JPanel holder = new JPanel(new BorderLayout());
        holder.add(rows, BorderLayout.NORTH);
        return holder;
    }

    static void addStatusRow(JPanel panel, GridBagConstraints c, int row, String title,
                             Component control, JLabel text) {
        JLabel heading = UiColors.mutedLabel(title);
        c.gridy = row;
        c.gridx = 0;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        panel.add(heading, c);
        c.gridx = 1;
        panel.add(control, c);
        c.gridx = 2;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        text.setMinimumSize(new Dimension(SHORTEST_STATUS, text.getPreferredSize().height));
        panel.add(text, c);
    }

    private static Component gap() {
        return Box.createHorizontalStrut(2);
    }

    void reloadVoice() {
        voicePanel.reload();
    }

    void reloadCharacters() {
        characterCombo.reload(isTracking() ? trackerStatus.characterName() : null);
        updateTrackerUi();
    }

    private void filamentChanged() {
        AbyssTier tier = (AbyssTier) tierCombo.getSelectedItem();
        AbyssWeather weather = (AbyssWeather) weatherCombo.getSelectedItem();
        if (tier != null) {
            appContext.settingsDao.set(SettingsDao.ABYSS_TIER, tier.name());
        }
        if (weather != null) {
            appContext.settingsDao.set(SettingsDao.ABYSS_WEATHER, weather.name());
        }
        AbyssFleet fleet = (AbyssFleet) fleetCombo.getSelectedItem();
        if (fleet != null) {
            appContext.settingsDao.set(SettingsDao.ABYSS_FLEET, fleet.name());
        }
        appContext.abyssTrackerService.changeFilament(tier, weather, fleet);
    }

    private EveCharacter selectedCharacter() {
        return characterCombo.selectedCharacter();
    }

    private boolean isTracking() {
        return trackerStatus != null && trackerStatus.phase() != Phase.STOPPED;
    }

    private void toggleTracking() {
        if (isTracking()) {
            stoppingByUser = appContext.abyssTrackerService.status().phase() != Phase.STOPPED;
            appContext.abyssTrackerService.stop();
            return;
        }
        EveCharacter character = selectedCharacter();
        if (character == null) {
            JOptionPane.showMessageDialog(near, "Add a character first from File > Characters.",
                    "Abyss Tracking", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (!AbyssTrackerService.canTrack(character)) {
            JOptionPane.showMessageDialog(near,
                    character.characterName() + " has to log in again so Isolated Tech may read its location and "
                            + "ship.\n\nOpen File > Characters, click Add Character and log in with "
                            + character.characterName() + ".\nIts data stays as it is. Then start tracking again.",
                    "Abyss Tracking", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            appContext.abyssTrackerService.start(character, (AbyssTier) tierCombo.getSelectedItem(),
                    (AbyssWeather) weatherCombo.getSelectedItem(), (AbyssFleet) fleetCombo.getSelectedItem());
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Couldn't start Abyss tracking", e);
            JOptionPane.showMessageDialog(near, e.getMessage(), "Abyss Tracking", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void onTrackerEvent(AbyssTrackerService.Event event) {
        trackerStatus = event.status();
        updateTrackerUi();
        Status status = event.status();
        switch (event.type()) {
            case STARTED -> {
                stoppingByUser = false;
                cargo.trackingStarted();
            }
            case ENTERED_ABYSS -> {
                if (status.fleet() != null && status.fleet() != fleetCombo.getSelectedItem()) {
                    fleetCombo.setSelectedItem(status.fleet());
                }
                notifier.accept("Entered the Abyss",
                        status.characterName() + " entered the Abyss. The 20 minute timer is running.");
            }
            case LEFT_ABYSS -> runFinished(event.run());
            case STOPPED -> {
                cargo.trackingStopped();
                if (stoppingByUser) {
                    stoppingByUser = false;
                } else if (status.message() != null) {
                    notifier.accept("Abyss tracking stopped", status.message());
                }
            }
            default -> {
            }
        }
    }

    private void runFinished(AbyssalRun run) {
        reloadRuns.run();
        if (run == null) {
            return;
        }
        String time = AbyssRunsTableModel.formatDuration(run.durationSeconds());
        notifier.accept(run.survived() ? "Abyss run saved" : "Abyss run saved - ship lost",
                run.characterName() + " left the Abyss after " + time
                        + ". Copy your cargo in EVE (Ctrl+A, Ctrl+C) to count the loot.");
        if (lootPromptCheck.isSelected() && (lootDialog == null || !lootDialog.isDisplayable())) {
            lootDialog = new AbyssRunDialog(SwingUtilities.getWindowAncestor(near), appContext, run,
                    Details.OF_A_NEW_RUN, reloadRuns);
            lootDialog.setAutoRequestFocus(false);
            lootDialog.setVisible(true);
        }
        cargo.runFinished(run);
    }

    private void updateTrackerUi() {
        boolean tracking = isTracking();
        trackButton.setText(tracking ? "Stop Tracking" : "Start Tracking");
        trackButton.setIcon(tracking ? Icons.CANCEL : Icons.PLAY);
        characterCombo.setEnabled(!tracking);
        if (tracking && trackerStatus.characterName() != null
                && !trackerStatus.characterName().equals(characterCombo.getSelectedItem())) {
            characterCombo.setSelectedItem(trackerStatus.characterName());
        }
        String message = trackerStatus == null ? null : trackerStatus.message();
        if (!tracking) {
            EveCharacter character = selectedCharacter();
            if (character != null && !AbyssTrackerService.canTrack(character)) {
                message = character.characterName() + " has to log in again (File > Characters) before tracking.";
            } else if (message == null) {
                message = "Start tracking, then take a filament in EVE. The timer starts when you enter the Abyss.";
            }
        }
        statusLabel.setText(message == null ? " " : message);
        updateTimer();
        cargo.showCargo();
    }

    private void updateTimer() {
        if (trackerStatus == null || trackerStatus.phase() != Phase.IN_ABYSS
                || trackerStatus.enteredAt() == null) {
            timerLabel.setText("--:--");
            timerLabel.setForeground(UIManager.getColor("Label.foreground"));
            return;
        }
        long elapsed = Math.max(0, Duration.between(trackerStatus.enteredAt(), Instant.now()).toSeconds());
        long left = Math.max(0, RUN_LIMIT_SECONDS - elapsed);
        timerLabel.setText(AbyssRunsTableModel.formatDuration(elapsed) + "   ("
                + AbyssRunsTableModel.formatDuration(left) + " left)");
        timerLabel.setForeground(left <= WARNING_SECONDS ? UiColors.danger() : UIManager.getColor("Label.foreground"));
    }

    private final class CargoPage implements AbyssCargo.Page {

        @Override
        public boolean isTracking() {
            return AbyssTracking.this.isTracking();
        }

        @Override
        public Status status() {
            return trackerStatus;
        }

        @Override
        public EveCharacter cargoCharacter() {
            if (isTracking() && trackerStatus.characterId() != null) {
                long id = trackerStatus.characterId();
                return characterCombo.find(id).orElse(selectedCharacter());
            }
            return selectedCharacter();
        }

        @Override
        public boolean giveToRunWindow(AbyssalRun run, String cargoAfter) {
            if (lootDialog == null || !lootDialog.isDisplayable() || lootDialog.runId() != run.id()) {
                return false;
            }
            lootDialog.setCargoAfter(cargoAfter);
            return true;
        }

        @Override
        public void lootCounted() {
            reloadRuns.run();
        }
    }
}
