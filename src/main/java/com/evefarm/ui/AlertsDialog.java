package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.service.AlertService;
import com.evefarm.service.IntelService;
import com.evefarm.service.VoiceService;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;

import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

final class AlertsDialog extends JDialog {

    private final SettingsDao settingsDao;
    private final AlertService alerts;
    private final VoiceService voiceService;
    private final int volumeBefore;
    private boolean saved;
    private final JCheckBox playerBox = new JCheckBox("A player attacks one of your characters");
    private final JCheckBox decloakBox = new JCheckBox("One of your characters is decloaked");
    private final JCheckBox npcBox = new JCheckBox("NPCs attack one of your characters");
    private final JCheckBox intelBox = new JCheckBox("Intel reports a hostile within");
    private final JSpinner jumpsSpinner = new JSpinner(new SpinnerNumberModel(5, 0, 50, 1));
    private final JCheckBox desktopBox = new JCheckBox("A desktop notification");
    private final JCheckBox voiceBox = new JCheckBox("A voice");
    private final JSlider volumeSlider = new JSlider(0, 100, 100);

    AlertsDialog(Frame owner, SettingsDao settingsDao, AlertService alerts, VoiceService voiceService,
                 boolean gameLogsFound) {
        super(owner, "Alerts", true);
        this.settingsDao = settingsDao;
        this.alerts = alerts;
        this.voiceService = voiceService;
        this.volumeBefore = Math.clamp(settingsDao.getInt(SettingsDao.VOICE_VOLUME, 100), 0, 100);

        JButton test = new JButton("Test", FontAwesome.menu("play"));
        test.setToolTipText("Shows and says an example alert, as ticked above");
        test.addActionListener(e -> test());
        String note = note(gameLogsFound, voiceService.isAvailable());
        JLabel noteLabel = UiColors.mutedLabel(note);
        if (!gameLogsFound || !voiceService.isAvailable()) {
            noteLabel.setIcon(Icons.WARNING);
        }

        JPanel content = new JPanel(new BorderLayout(0, Dialogs.MARGIN));
        content.add(buildForm(), BorderLayout.CENTER);
        content.add(noteLabel, BorderLayout.SOUTH);
        Dialogs.fill(this, content, Dialogs.confirming(this, Dialogs.save(this::save), test, Dialogs.cancel(this)));
        load();
        volumeSlider.addChangeListener(e -> voiceService.setVolume(volumeSlider.getValue()));
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                if (!saved) {
                    voiceService.setVolume(volumeBefore);
                }
            }
        });
        pack();
        setLocationRelativeTo(owner);
    }

    static String note(boolean gameLogsFound, boolean voiceAvailable) {
        if (!gameLogsFound) {
            return "EVE's Gamelogs folder wasn't found. Set it in Options > Settings.";
        }
        if (!voiceAvailable) {
            return "No speech program found: install speech-dispatcher or espeak-ng to hear the voice.";
        }
        return "Read from EVE's Gamelogs and chat logs while Isolated Tech runs, with the game in English.";
    }

    private JPanel buildForm() {
        npcBox.setToolTipText("Also every time rats or mission NPCs start shooting, at most once a minute");
        playerBox.setToolTipText("Damage, misses, warp scrambles, jams and energy neutralizers from other players. "
                + "Your own characters don't count");
        decloakBox.setToolTipText("Your cloak deactivates because something is too close");

        JPanel events = new JPanel(new GridLayout(0, 1));
        events.add(playerBox);
        events.add(decloakBox);
        events.add(npcBox);
        intelBox.setToolTipText("A system named in the channels you chose in the Intel tab of the map");
        intelBox.addActionListener(e -> jumpsSpinner.setEnabled(intelBox.isSelected()));
        JPanel intel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        intel.add(intelBox);
        intel.add(Box.createHorizontalStrut(6));
        intel.add(jumpsSpinner);
        intel.add(Box.createHorizontalStrut(6));
        intel.add(new JLabel("jumps"));
        events.add(intel);
        JPanel ways = new JPanel(new GridLayout(0, 1));
        ways.add(desktopBox);
        ways.add(voiceBox);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.anchor = GridBagConstraints.NORTHWEST;
        addRow(form, c, 0, "Tell me when:", events);
        addRow(form, c, 1, "Tell me with:", ways);
        volumeSlider.setToolTipText("How loud the voice is, also for the aggro voice in the Abyss tab");
        addRow(form, c, 2, "Voice volume:", volumeSlider);
        return form;
    }

    private static void addRow(JPanel form, GridBagConstraints c, int row, String label, java.awt.Component field) {
        c.gridx = 0;
        c.gridy = row;
        c.insets = new Insets(4, 0, 4, 12);
        form.add(new JLabel(label), c);
        c.gridx = 1;
        c.insets = new Insets(4, 0, 4, 0);
        form.add(field, c);
    }

    private void load() {
        playerBox.setSelected(alerts.isOn(SettingsDao.ALERT_PLAYER_ATTACK));
        decloakBox.setSelected(alerts.isOn(SettingsDao.ALERT_DECLOAK));
        npcBox.setSelected(alerts.isOn(SettingsDao.ALERT_NPC_ATTACK));
        intelBox.setSelected(alerts.isOn(SettingsDao.ALERT_INTEL));
        jumpsSpinner.setValue(Math.clamp(settingsDao.getInt(SettingsDao.ALERT_INTEL_JUMPS,
                IntelService.DEFAULT_ALERT_JUMPS), 0, 50));
        jumpsSpinner.setEnabled(intelBox.isSelected());
        desktopBox.setSelected(alerts.isOn(SettingsDao.ALERT_DESKTOP));
        voiceBox.setSelected(alerts.isOn(SettingsDao.ALERT_VOICE));
        volumeSlider.setValue(volumeBefore);
        voiceService.setVolume(volumeBefore);
    }

    private void test() {
        alerts.preview(desktopBox.isSelected(), voiceBox.isSelected());
    }

    private void save() {
        settingsDao.set(SettingsDao.ALERT_PLAYER_ATTACK, String.valueOf(playerBox.isSelected()));
        settingsDao.set(SettingsDao.ALERT_DECLOAK, String.valueOf(decloakBox.isSelected()));
        settingsDao.set(SettingsDao.ALERT_NPC_ATTACK, String.valueOf(npcBox.isSelected()));
        settingsDao.set(SettingsDao.ALERT_INTEL, String.valueOf(intelBox.isSelected()));
        settingsDao.set(SettingsDao.ALERT_INTEL_JUMPS, String.valueOf(jumpsSpinner.getValue()));
        settingsDao.set(SettingsDao.ALERT_DESKTOP, String.valueOf(desktopBox.isSelected()));
        settingsDao.set(SettingsDao.ALERT_VOICE, String.valueOf(voiceBox.isSelected()));
        settingsDao.set(SettingsDao.VOICE_VOLUME, String.valueOf(volumeSlider.getValue()));
        alerts.apply();
        saved = true;
        dispose();
    }
}
