package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.AbyssalCargo;
import com.evefarm.model.AbyssalRun;
import com.evefarm.model.EveCharacter;
import com.evefarm.service.AbyssCargoRouter;
import com.evefarm.service.AbyssLootService;
import com.evefarm.service.AbyssRunService;
import com.evefarm.service.AbyssTrackerService.Status;
import com.evefarm.service.CargoParser;
import com.evefarm.ui.base.Icons;
import com.evefarm.util.Text;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

final class AbyssCargo {

    interface Page {

        boolean isTracking();

        Status status();

        EveCharacter cargoCharacter();

        boolean giveToRunWindow(AbyssalRun run, String cargo);

        void lootCounted();
    }

    private static final Logger LOG = Logger.getLogger(AbyssCargo.class.getName());
    private static final DateTimeFormatter COPY_TIME = DateTimeFormatter.ofPattern("HH:mm")
            .withZone(ZoneId.systemDefault());

    private final AbyssLootService lootService;
    private final AbyssRunService runService;
    private final SettingsDao settingsDao;
    private final BiConsumer<String, String> notifier;
    private final Component near;
    private final Page page;
    private final JButton pasteBeforeButton = new JButton("Paste Cargo Before", Icons.CLIPBOARD);
    private final JLabel cargoLabel = new ClippedLabel();
    private final AbyssCargoRouter router = new AbyssCargoRouter();
    private final CargoClipboardWatcher clipboardWatcher = new CargoClipboardWatcher(this::clipboardChanged);
    private Long beforeCopiedFor;
    private Instant beforeCopiedAt;
    private String note;

    AbyssCargo(AbyssLootService lootService, AbyssRunService runService, SettingsDao settingsDao,
               BiConsumer<String, String> notifier, Component near, Page page) {
        this.lootService = lootService;
        this.runService = runService;
        this.settingsDao = settingsDao;
        this.notifier = notifier;
        this.near = near;
        this.page = page;
        pasteBeforeButton.setToolTipText("Use what you copied from your cargo in EVE as the cargo before the next run");
        pasteBeforeButton.addActionListener(e -> pasteCargoBefore());
    }

    void addRow(JPanel rows, GridBagConstraints c, int row) {
        AbyssTracking.addStatusRow(rows, c, row, "Cargo", pasteBeforeButton, cargoLabel);
    }

    void trackingStarted() {
        router.reset();
        note = null;
        clipboardWatcher.start();
    }

    void trackingStopped() {
        clipboardWatcher.stop();
        router.reset();
    }

    void runFinished(AbyssalRun run) {
        note = "Waiting for the cargo after the run - copy it in EVE (Ctrl+A, Ctrl+C)";
        router.runFinished(run, Instant.now()).ifPresent(this::useCargoAfter);
        showCargo();
    }

    private void clipboardChanged(String text) {
        if (!page.isTracking() || !CargoParser.looksLikeEveCopy(text)) {
            return;
        }
        Instant copiedAt = Instant.now();
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() {
                return lootService.recognizedItems(text);
            }

            @Override
            protected void done() {
                try {
                    if (get() > 0) {
                        cargoCopied(text, copiedAt);
                    }
                } catch (Exception e) {
                    LOG.log(Level.FINE, "Couldn't read the copied cargo", e);
                }
            }
        }.execute();
    }

    private void cargoCopied(String cargo, Instant copiedAt) {
        if (!page.isTracking()) {
            return;
        }
        switch (router.copied(page.status().phase(), cargo, copiedAt)) {
            case AbyssCargoRouter.Before before -> {
                saveCargoBefore(page.status().characterId(), before.cargo(), copiedAt);
                note = null;
            }
            case AbyssCargoRouter.After after -> useCargoAfter(after);
            case AbyssCargoRouter.Held _ -> note = "Cargo copied in the Abyss - it counts as the cargo after the run";
            case AbyssCargoRouter.Ignored _ -> {
            }
        }
        showCargo();
    }

    private void saveCargoBefore(long characterId, String cargo, Instant copiedAt) {
        settingsDao.set(SettingsDao.ABYSS_CARGO_PREFIX + characterId, cargo);
        beforeCopiedFor = characterId;
        beforeCopiedAt = copiedAt;
    }

    private void useCargoAfter(AbyssCargoRouter.After after) {
        AbyssalRun run = after.run();
        String before = settingsDao.getOrDefault(SettingsDao.ABYSS_CARGO_PREFIX + run.characterId(), "");
        saveCargoBefore(run.characterId(), after.cargo(), Instant.now());
        if (page.giveToRunWindow(run, after.cargo())) {
            note = "Cargo after the run copied into the run window";
            return;
        }
        note = "Counting the loot of the last run...";
        countLoot(run, before, after.cargo());
    }

    private void countLoot(AbyssalRun run, String before, String after) {
        new SwingWorker<AbyssalRun, Void>() {
            private AbyssLootService.LootResult result;

            @Override
            protected AbyssalRun doInBackground() {
                result = lootService.calculate(before, after);
                return runService.saveLoot(run.id(), result, new AbyssalCargo(before, after))
                        .orElse(null);
            }

            @Override
            protected void done() {
                try {
                    AbyssalRun counted = get();
                    if (counted != null) {
                        note = "Loot of the last run: " + AbyssStatsPane.compact(counted.lootValue())
                                + (result.ignored().isEmpty() ? ""
                                : ", " + Text.count(result.ignored().size(), "ignored item") + " left out")
                                + (result.unknownNames().isEmpty() ? ""
                                : " (" + Text.count(result.unknownNames().size(), "item") + " not recognised)");
                        notifier.accept("Abyss loot counted", counted.characterName() + ": "
                                + AbyssStatsPane.compact(counted.lootValue()) + " of loot, profit "
                                + AbyssStatsPane.compact(counted.profit()) + ".");
                        page.lootCounted();
                    } else {
                        note = null;
                    }
                } catch (Exception e) {
                    LOG.log(Level.WARNING, "Failed to count the loot of Abyssal run " + run.id(), e);
                    note = "Couldn't count the loot - edit the run to paste the cargo";
                }
                showCargo();
            }
        }.execute();
    }

    private void pasteCargoBefore() {
        EveCharacter character = page.cargoCharacter();
        if (character == null) {
            return;
        }
        String text = CargoClipboardWatcher.readSystemClipboard();
        clipboardWatcher.markSeen(text);
        if (text == null || text.isBlank()) {
            showNoCargo();
            return;
        }
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() {
                return lootService.recognizedItems(text);
            }

            @Override
            protected void done() {
                try {
                    if (get() == 0) {
                        showNoCargo();
                        return;
                    }
                    saveCargoBefore(character.characterId(), text, Instant.now());
                    note = null;
                    showCargo();
                } catch (Exception e) {
                    LOG.log(Level.WARNING, "Couldn't read the pasted cargo", e);
                }
            }
        }.execute();
    }

    private void showNoCargo() {
        JOptionPane.showMessageDialog(near,
                "The clipboard doesn't hold any EVE items.\n\nIn EVE open your cargo hold, press Ctrl+A and Ctrl+C, "
                        + "then click Paste Cargo Before again.",
                "Paste Cargo Before", JOptionPane.INFORMATION_MESSAGE);
    }

    void showCargo() {
        EveCharacter character = page.cargoCharacter();
        if (character == null) {
            cargoLabel.setText(" ");
            return;
        }
        String cargo = settingsDao.getOrDefault(SettingsDao.ABYSS_CARGO_PREFIX + character.characterId(), "");
        int items = CargoParser.parse(cargo).size();
        String before;
        if (items == 0) {
            before = "Before the run: none yet - in EVE open your cargo and press Ctrl+A, Ctrl+C";
        } else if (beforeCopiedAt != null && beforeCopiedFor != null && beforeCopiedFor == character.characterId()) {
            before = "Before the run: " + Text.count(items, "item") + ", copied at "
                    + COPY_TIME.format(beforeCopiedAt);
        } else {
            before = "Before the run: " + Text.count(items, "item") + ", saved earlier";
        }
        cargoLabel.setText(note == null ? before : before + "  ·  " + note);
    }
}
