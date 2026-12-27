package com.evefarm.service;

import com.evefarm.db.dao.AbyssalRunDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.AbyssalCargo;
import com.evefarm.model.AbyssalLoot;
import com.evefarm.model.AbyssalRun;
import com.evefarm.service.AbyssLootService.LootResult;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class AbyssRunService {

    public record Details(AbyssalCargo cargo, List<AbyssalLoot> loot, boolean latest) {

        public static final Details OF_A_NEW_RUN = new Details(null, List.of(), true);
    }

    private final AbyssalRunDao runDao;
    private final SettingsDao settingsDao;

    public AbyssRunService(AbyssalRunDao runDao, SettingsDao settingsDao) {
        this.runDao = runDao;
        this.settingsDao = settingsDao;
    }

    public List<AbyssalRun> runs() {
        return runDao.listRuns();
    }

    public List<String> shipNames() {
        return runDao.listShipNames();
    }

    public Details details(AbyssalRun run) {
        return new Details(runDao.findCargo(run.id()).orElse(null), runDao.listLoot(run.id()),
                isLatest(run.characterId(), run.id()));
    }

    public void save(AbyssalRun run, List<AbyssalLoot> loot, AbyssalCargo cargo, boolean newCargoAfter) {
        long id = runDao.save(run, loot, cargo);
        if (newCargoAfter && isLatest(run.characterId(), id)) {
            settingsDao.set(SettingsDao.ABYSS_CARGO_PREFIX + run.characterId(), cargo.after());
        }
    }

    public Optional<AbyssalRun> saveLoot(long runId, LootResult loot, AbyssalCargo cargo) {
        return runDao.find(runId).map(run -> {
            AbyssalRun counted = run.withLootValue(loot.totalValue());
            runDao.save(counted, loot.items(), cargo);
            return counted;
        });
    }

    public void delete(long runId) {
        runDao.delete(runId);
    }

    public Map<Integer, String> ignoredItems() {
        return runDao.listIgnoredItems();
    }

    public void ignore(Map<Integer, String> namesByType) {
        runDao.ignoreItems(namesByType);
    }

    public void stopIgnoring(Collection<Integer> typeIds) {
        runDao.unignoreItems(typeIds);
    }

    private boolean isLatest(long characterId, long runId) {
        return runDao.findLatestId(characterId).filter(latest -> latest == runId).isPresent();
    }
}
