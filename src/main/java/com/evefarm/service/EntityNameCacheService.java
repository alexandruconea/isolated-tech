package com.evefarm.service;

import com.evefarm.db.dao.EntityNameCacheDao;
import com.evefarm.esi.IdLookup;
import com.evefarm.esi.UniverseApi;
import com.evefarm.esi.dto.UniverseNameDto;
import com.evefarm.model.Party;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class EntityNameCacheService {

    private static final Logger LOG = Logger.getLogger(EntityNameCacheService.class.getName());
    private static final Duration MAX_AGE = Duration.ofDays(7);

    private final UniverseApi universeApi;
    private final EntityNameCacheDao entityNameCacheDao;

    public EntityNameCacheService(UniverseApi universeApi, EntityNameCacheDao entityNameCacheDao) {
        this.universeApi = universeApi;
        this.entityNameCacheDao = entityNameCacheDao;
    }

    public void resolveEntities(Collection<Long> entityIds) {
        List<Long> positiveIds = entityIds.stream().filter(id -> id > 0).distinct().toList();
        Set<Long> recent = entityNameCacheDao.findIdsCheckedSince(positiveIds, Instant.now().minus(MAX_AGE));
        List<Long> toLookUp = positiveIds.stream().filter(id -> !recent.contains(id)).toList();
        if (toLookUp.isEmpty()) {
            return;
        }
        Set<Long> outdated = entityNameCacheDao.findExistingIds(toLookUp);
        lookUp(toLookUp.stream().filter(id -> !outdated.contains(id)).toList(),
                ids -> entityNameCacheDao.saveAll(ids.stream().map(EntityNameCacheService::unknown).toList()));
        lookUp(toLookUp.stream().filter(outdated::contains).toList(), entityNameCacheDao::markChecked);
    }

    private static Party unknown(long id) {
        return new Party(id, "#" + id, "unknown");
    }

    private void lookUp(List<Long> ids, Consumer<Set<Long>> whenNotNamed) {
        if (ids.isEmpty()) {
            return;
        }
        try {
            IdLookup.Answer<UniverseNameDto> answer = IdLookup.skippingInvalidIds(ids, universeApi::resolveNames);
            Set<Long> notNamed = new LinkedHashSet<>(ids);
            notNamed.removeAll(answer.notAsked());
            answer.found().forEach(entity -> notNamed.remove(entity.id()));
            entityNameCacheDao.saveAll(answer.found().stream()
                    .map(entity -> new Party(entity.id(), entity.name(), entity.category())).toList());
            whenNotNamed.accept(notNamed);
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to resolve entity names", e);
        }
    }

    public Map<Long, String> resolveEntityNames(Collection<Long> entityIds) {
        resolveEntities(entityIds);
        return savedNames(entityIds);
    }

    public Map<Long, String> savedNames(Collection<Long> entityIds) {
        return entityNameCacheDao.findNames(entityIds);
    }
}
