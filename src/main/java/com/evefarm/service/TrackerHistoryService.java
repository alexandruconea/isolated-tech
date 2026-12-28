package com.evefarm.service;

import com.evefarm.db.dao.SkillPointFilterDao;
import com.evefarm.db.dao.SnapshotDao;
import com.evefarm.model.SkillPointFilter;
import com.evefarm.model.TrackerSnapshot;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class TrackerHistoryService {

    private final SnapshotDao snapshotDao;
    private final CorporationTracker corporationTracker;
    private final SkillPointFilterDao skillPointFilterDao;

    public TrackerHistoryService(SnapshotDao snapshotDao, CorporationTracker corporationTracker,
                                 SkillPointFilterDao skillPointFilterDao) {
        this.snapshotDao = snapshotDao;
        this.corporationTracker = corporationTracker;
        this.skillPointFilterDao = skillPointFilterDao;
    }

    public List<TrackerSnapshot> snapshots(Set<Long> characterIds, Set<Long> corporationIds, Instant from,
                                           Instant to) {
        List<TrackerSnapshot> snapshots = new ArrayList<>(snapshotDao.listBetween(characterIds, from, to));
        snapshots.addAll(corporationTracker.snapshots(corporationIds, from, to));
        snapshots.sort(Comparator.comparing(TrackerSnapshot::capturedAt));
        return snapshots;
    }

    public void delete(List<TrackerSnapshot> snapshots) {
        snapshotDao.delete(snapshots.stream().filter(snapshot -> !snapshot.corporation()).toList());
        corporationTracker.delete(snapshots.stream().filter(TrackerSnapshot::corporation).toList());
    }

    public Map<Long, SkillPointFilter> skillPointFilters() {
        return skillPointFilterDao.byCharacter();
    }

    public void saveSkillPointFilters(Map<Long, SkillPointFilter> byCharacter) {
        skillPointFilterDao.save(byCharacter);
    }
}
