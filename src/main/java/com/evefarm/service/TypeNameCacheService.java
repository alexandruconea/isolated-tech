package com.evefarm.service;

import com.evefarm.db.dao.TypeCacheDao;
import com.evefarm.esi.UniverseApi;
import com.evefarm.esi.dto.UniverseCategoryDto;
import com.evefarm.esi.dto.UniverseGroupDto;
import com.evefarm.esi.dto.UniverseTypeDto;
import com.evefarm.model.TypeInfo;
import com.evefarm.util.Parallel;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class TypeNameCacheService {

    private static final Logger LOG = Logger.getLogger(TypeNameCacheService.class.getName());
    private static final int PARALLEL_REQUESTS = 10;

    private final UniverseApi universeApi;
    private final TypeCacheDao typeCacheDao;
    private final Map<Integer, UniverseGroupDto> groupCache = new ConcurrentHashMap<>();
    private final Map<Integer, UniverseCategoryDto> categoryCache = new ConcurrentHashMap<>();

    public TypeNameCacheService(UniverseApi universeApi, TypeCacheDao typeCacheDao) {
        this.universeApi = universeApi;
        this.typeCacheDao = typeCacheDao;
    }

    public TypeInfo resolveType(int typeId) {
        return findType(typeId).orElseGet(() -> new TypeInfo(typeId, "Type #" + typeId, null, null, 0));
    }

    public Optional<TypeInfo> findType(int typeId) {
        return typeCacheDao.find(typeId).or(() -> fetchAndCache(typeId));
    }

    public void resolveTypes(Collection<Integer> typeIds) {
        Set<Integer> cached = typeCacheDao.findExistingIds(typeIds);
        List<Integer> missing = typeIds.stream()
                .distinct()
                .filter(id -> !cached.contains(id))
                .toList();
        Parallel.each(missing, PARALLEL_REQUESTS, this::fetchAndCache);
    }

    private Optional<TypeInfo> fetchAndCache(int typeId) {
        try {
            UniverseTypeDto type = universeApi.getType(typeId);
            UniverseGroupDto group = groupCache.computeIfAbsent(type.groupId(), universeApi::getGroup);
            UniverseCategoryDto category = categoryCache.computeIfAbsent(group.categoryId(), universeApi::getCategory);

            TypeInfo info = new TypeInfo(
                    type.typeId(), type.name(), group.name(), category.name(),
                    type.volume() == null ? 0 : type.volume());
            typeCacheDao.upsert(info, group.groupId(), category.categoryId());
            return Optional.of(info);
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to resolve type " + typeId, e);
            return Optional.empty();
        }
    }
}
