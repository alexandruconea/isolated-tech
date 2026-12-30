package com.evefarm.service;

import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.esi.EsiException;
import com.evefarm.esi.SdeApi;
import com.evefarm.esi.UniverseApi;
import com.evefarm.esi.dto.SdeStationDto;
import com.evefarm.esi.dto.StructureDto;
import com.evefarm.esi.dto.UniverseNameDto;
import com.evefarm.util.Parallel;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LocationNameCacheService {

    private static final Logger LOG = Logger.getLogger(LocationNameCacheService.class.getName());
    private static final int PARALLEL_REQUESTS = 10;

    private static final long STRUCTURE_ID_THRESHOLD = 1_000_000_000_000L;
    private static final long MIN_POTENTIAL_STRUCTURE_ID = 100_000_000L;
    private static final long FIRST_SOLAR_SYSTEM_ID = 30_000_000L;
    private static final long END_SOLAR_SYSTEM_IDS = 33_000_000L;
    private static final long ASSET_SAFETY_ID = 2004L;

    private final UniverseApi universeApi;
    private final SdeApi sde;
    private final LocationCacheDao locationCacheDao;

    public LocationNameCacheService(UniverseApi universeApi, SdeApi sde, LocationCacheDao locationCacheDao) {
        this.universeApi = universeApi;
        this.sde = sde;
        this.locationCacheDao = locationCacheDao;
    }

    String resolveLocation(long locationId, long characterId, String accessToken) {
        Optional<String> cached = locationCacheDao.findName(locationId, characterId);
        if (cached.isPresent()) {
            return cached.get();
        }

        if (locationId == ASSET_SAFETY_ID) {
            locationCacheDao.upsert(locationId, "Asset Safety", "other", null);
            return "Asset Safety";
        }
        if (locationId >= STRUCTURE_ID_THRESHOLD) {
            return resolveStructure(locationId, characterId, accessToken);
        }
        if (locationId >= FIRST_SOLAR_SYSTEM_ID && locationId < END_SOLAR_SYSTEM_IDS) {
            return resolveSolarSystem(locationId);
        }
        return resolveStation(locationId, characterId, accessToken);
    }

    public void resolveLocations(Collection<Long> locationIds, long characterId, String accessToken) {
        Set<Long> cached = locationCacheDao.findExistingIds(locationIds, characterId);
        List<Long> missing = locationIds.stream()
                .distinct()
                .filter(id -> !cached.contains(id))
                .toList();
        Parallel.each(missing, PARALLEL_REQUESTS, id -> resolveLocation(id, characterId, accessToken));
    }

    private String resolveStation(long locationId, long characterId, String accessToken) {
        try {
            SdeStationDto station = sde.station(locationId).orElse(null);
            if (station == null && locationId >= MIN_POTENTIAL_STRUCTURE_ID) {
                return resolveStructure(locationId, characterId, accessToken);
            }
            String name = station == null ? null : publicName(locationId).orElse(null);
            if (name == null) {
                return cacheUnknown(locationId, "Unknown Location #" + locationId);
            }
            locationCacheDao.upsert(locationId, name, "station", station.solarSystemId(), station.typeId());
            return name;
        } catch (Exception e) {
            return transientFailure("station", locationId, e);
        }
    }

    private String resolveStructure(long locationId, long characterId, String accessToken) {
        try {
            StructureDto structure = universeApi.getStructure(locationId, accessToken);
            locationCacheDao.upsert(locationId, structure.name(), "structure", structure.solarSystemId(),
                    structure.typeId());
            return structure.name();
        } catch (EsiException e) {
            String unnamed = "Private Structure #" + locationId;
            if (e.statusCode() == 403) {
                locationCacheDao.saveRefused(locationId, characterId, unnamed);
                return unnamed;
            }
            if (e.isNothingThere()) {
                return cacheUnknown(locationId, unnamed);
            }
            return transientFailure("structure", locationId, e);
        } catch (Exception e) {
            return transientFailure("structure", locationId, e);
        }
    }

    private String resolveSolarSystem(long systemId) {
        try {
            String name = publicName(systemId).orElse(null);
            if (name == null) {
                return cacheUnknown(systemId, "Unknown System #" + systemId);
            }
            locationCacheDao.upsert(systemId, name, "solar_system", systemId);
            return name;
        } catch (Exception e) {
            return transientFailure("solar system", systemId, e);
        }
    }

    private Optional<String> publicName(long id) {
        try {
            return universeApi.resolveNames(List.of(id)).stream().filter(found -> found.id() == id)
                    .map(UniverseNameDto::name).findFirst();
        } catch (EsiException e) {
            if (e.isNothingThere()) {
                return Optional.empty();
            }
            throw e;
        }
    }

    private static String transientFailure(String what, long id, Exception e) {
        String status = e instanceof EsiException esi ? " (HTTP " + esi.statusCode() + ")" : "";
        LOG.log(Level.WARNING, "Transient failure resolving " + what + " " + id + status
                + " - not caching, will retry later", e);
        return "Location #" + id;
    }

    private String cacheUnknown(long locationId, String name) {
        locationCacheDao.saveUnknown(locationId, name);
        return name;
    }
}
