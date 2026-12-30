package com.evefarm.service;

import com.evefarm.db.dao.TypeCacheDao;
import com.evefarm.esi.SdeApi;
import com.evefarm.esi.dto.SdeCategoryDto;
import com.evefarm.esi.dto.SdeGroupDto;
import com.evefarm.esi.dto.SdeTypeDto;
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

    private final SdeApi sde;
    private final TypeCacheDao typeCacheDao;
    private final Map<Integer, SdeGroupDto> groupCache = new ConcurrentHashMap<>();
    private final Map<Integer, SdeCategoryDto> categoryCache = new ConcurrentHashMap<>();

    public TypeNameCacheService(SdeApi sde, TypeCacheDao typeCacheDao) {
        this.sde = sde;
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
            SdeTypeDto type = sde.type(typeId).orElseThrow();
            SdeGroupDto group = groupCache.computeIfAbsent(type.groupId(), id -> sde.group(id).orElseThrow());
            SdeCategoryDto category = categoryCache.computeIfAbsent(group.categoryId(),
                    id -> sde.category(id).orElseThrow());

            TypeInfo info = new TypeInfo(type.typeId(), type.name(), group.name(), category.name(), type.volume());
            typeCacheDao.upsert(info, group.groupId(), category.categoryId());
            return Optional.of(info);
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to resolve type " + typeId, e);
            return Optional.empty();
        }
    }
}
