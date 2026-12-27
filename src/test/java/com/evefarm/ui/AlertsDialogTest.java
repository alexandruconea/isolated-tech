package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.service.AlertService;
import com.evefarm.service.VoiceService;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import javax.swing.AbstractButton;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import java.awt.GraphicsEnvironment;
import java.util.List;
import java.util.stream.Stream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AlertsDialogTest {

    private static final String PLAYER = "A player attacks one of your characters";
    private static final String NPC = "NPCs attack one of your characters";
    private static final String INTEL = "Intel reports a hostile within";
    private static final String DESKTOP = "A desktop notification";
    private static final String VOICE = "A voice";

    private final AlertService alerts = mock(AlertService.class);
    private final VoiceService voice = mock(VoiceService.class);
    private SettingsDao settings;
    private AlertsDialog dialog;

    @BeforeEach
    void setUp() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        settings.set(SettingsDao.VOICE_VOLUME, "80");
        when(alerts.isOn(any())).thenAnswer(call -> "true".equals(settings.getOrDefault(call.getArgument(0), "true")));
        when(voice.isAvailable()).thenReturn(true);
        open();
    }

    private void open() {
        dialog = inTheWindow(() -> new AlertsDialog(null, settings, alerts, voice, true));
    }

    @AfterEach
    void close() {
        if (dialog != null) {
            runInTheWindow(dialog::dispose);
        }
    }

    private AbstractButton box(String text) {
        return Parts.button(dialog, text);
    }

    private JSpinner jumps() {
        return Parts.all(dialog, JSpinner.class).getFirst();
    }

    private JSlider volume() {
        return Parts.all(dialog, JSlider.class).getFirst();
    }

    @Test
    void whatIsChosenIsSavedUsedAndShownAgain() {
        assertEquals(5, jumps().getValue());
        runInTheWindow(() -> {
            box(NPC).doClick();
            box(DESKTOP).doClick();
            jumps().setValue(8);
            volume().setValue(35);
        });

        Parts.press(dialog, "Save");

        assertFalse(dialog.isDisplayable());
        assertEquals("false", settings.getOrDefault(SettingsDao.ALERT_NPC_ATTACK, ""));
        assertEquals("true", settings.getOrDefault(SettingsDao.ALERT_PLAYER_ATTACK, ""));
        verify(alerts).apply();
        runInTheWindow(() -> verify(voice, times(1)).setVolume(80));
        open();
        assertEquals(List.of(true, false, true, false, true), Stream.of(PLAYER, NPC, INTEL, DESKTOP, VOICE)
                .map(text -> box(text).isSelected()).toList());
        assertEquals(8, jumps().getValue());
        assertEquals(35, volume().getValue());
    }

    @Test
    void theVolumeIsHeardWhileItIsMovedAndGoesBackWhenNothingIsSaved() {
        runInTheWindow(() -> volume().setValue(10));
        Parts.press(dialog, "Cancel");

        runInTheWindow(() -> {
            InOrder order = inOrder(voice);
            order.verify(voice).setVolume(10);
            order.verify(voice).setVolume(80);
        });
        assertEquals("80", settings.getOrDefault(SettingsDao.VOICE_VOLUME, ""));
        verify(alerts, never()).apply();
    }

    @Test
    void anExampleIsGivenTheWayItIsTicked() {
        runInTheWindow(() -> box(VOICE).doClick());

        Parts.press(dialog, "Test");

        verify(alerts).preview(true, false);
    }

    @Test
    void theJumpsMatterOnlyWithIntel() {
        assertTrue(jumps().isEnabled());

        runInTheWindow(() -> box(INTEL).doClick());

        assertFalse(jumps().isEnabled());
    }

    @Test
    void whatIsMissingForTheAlertsIsSaid() {
        assertEquals("EVE's Gamelogs folder wasn't found. Set it in Options > Settings.",
                AlertsDialog.note(false, false));
        assertTrue(AlertsDialog.note(true, false).startsWith("No speech program found"));
        assertTrue(AlertsDialog.note(true, true).startsWith("Read from EVE's Gamelogs and chat logs"));
    }
}
