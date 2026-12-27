package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.FontAwesome;

import javax.swing.SwingUtilities;

public final class NpcKillsPanel extends SubTabs {

    private final LazyPage<OfficersPanel> officers;
    private final LazyPage<SpawnsPanel> spawns;
    private final LazyPage<KillsPanel> kills;

    public NpcKillsPanel(AppContext appContext) {
        this(appContext.settingsDao,
                new LazyPage<>(() -> new OfficersPanel(appContext.tableServices, appContext.officerService,
                        appContext.killService)),
                new LazyPage<>(() -> new SpawnsPanel(appContext.tableServices, appContext.officerService)),
                new LazyPage<>(() -> new KillsPanel(appContext.tableServices, appContext.characterService,
                        appContext.killService, appContext.killsReportService)));
        appContext.killService.addLogChangeListener(() -> SwingUtilities.invokeLater(this::refreshAfterScan));
    }

    private NpcKillsPanel(SettingsDao settingsDao, LazyPage<OfficersPanel> officers, LazyPage<SpawnsPanel> spawns,
                          LazyPage<KillsPanel> kills) {
        super(settingsDao, "kills",
                new Page("officers", "Officers", FontAwesome.menu("crown"), officers),
                new Page("spawns", "Spawns", FontAwesome.menu("users"), spawns),
                new Page("allKills", "All Kills", FontAwesome.menu("skull"), kills));
        this.officers = officers;
        this.spawns = spawns;
        this.kills = kills;
    }

    private void refreshAfterScan() {
        officers.ifShowing(OfficersPanel::onShown);
        spawns.ifShowing(SpawnsPanel::onShown);
        kills.ifShowing(KillsPanel::refreshKills);
    }
}
