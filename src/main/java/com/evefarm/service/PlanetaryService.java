package com.evefarm.service;

import com.evefarm.auth.AuthService;
import com.evefarm.auth.OAuthConfig;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.PlanetColonyDao;
import com.evefarm.esi.PlanetsApi;
import com.evefarm.esi.dto.PlanetDto;
import com.evefarm.esi.dto.PlanetLayoutDto;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import com.evefarm.model.PlanetPin;
import com.evefarm.model.PlanetRoute;
import com.evefarm.model.PlanetSchematic;
import com.evefarm.util.DateUtil;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class PlanetaryService {

    private static final Logger LOG = Logger.getLogger(PlanetaryService.class.getName());

    private final AuthService authService;
    private final CharacterDao characterDao;
    private final PlanetsApi planetsApi;
    private final CelestialNameService celestialNameService;
    private final PlanetColonyDao planetColonyDao;
    private final PlanetCatalogService catalogService;
    private final LocationNameCacheService locationNameCacheService;
    private final PriceService priceService;

    public PlanetaryService(AuthService authService, CharacterDao characterDao, PlanetsApi planetsApi,
                            CelestialNameService celestialNameService, PlanetColonyDao planetColonyDao,
                            PlanetCatalogService catalogService, LocationNameCacheService locationNameCacheService,
                            PriceService priceService) {
        this.authService = authService;
        this.characterDao = characterDao;
        this.planetsApi = planetsApi;
        this.celestialNameService = celestialNameService;
        this.planetColonyDao = planetColonyDao;
        this.catalogService = catalogService;
        this.locationNameCacheService = locationNameCacheService;
        this.priceService = priceService;
    }

    public void refreshColoniesForCharacter(long characterId) {
        CharacterScopes.require(characterDao, characterId, OAuthConfig.PLANETS_SCOPE,
                "read its planetary colonies");
        String accessToken = authService.getValidAccessToken(characterId);
        List<PlanetDto> planets = planetsApi.listColonies(characterId, accessToken);
        if (!planets.isEmpty()) {
            catalogService.refreshIfStale();
        }
        PlanetCatalog catalog = catalogService.catalog();

        Map<Long, String> names = planetColonyDao.planetNames(characterId);
        List<PlanetColonyDao.Entry> entries = new ArrayList<>();
        Set<Long> systemIds = new HashSet<>();
        Set<Integer> typeIds = new HashSet<>();
        for (PlanetDto planet : planets) {
            String layout = planetsApi.readLayout(characterId, planet.planetId(), accessToken);
            collectTypes(planetsApi.parseLayout(layout), catalog, typeIds);
            systemIds.add(planet.solarSystemId());
            String name = names.containsKey(planet.planetId()) ? names.get(planet.planetId())
                    : planetName(planet.planetId());
            entries.add(new PlanetColonyDao.Entry(planet.planetId(), planet.solarSystemId(), planet.planetType(),
                    name, planet.upgradeLevel(), planet.lastUpdate(), layout));
        }
        locationNameCacheService.resolveLocations(systemIds, characterId, accessToken);
        priceService.ensureFreshPrices(typeIds);
        planetColonyDao.replaceForCharacter(characterId, entries);
    }

    public List<PlanetColony> colonies() {
        return planetColonyDao.list().stream().map(this::colony).toList();
    }

    private PlanetColony colony(PlanetColonyDao.Stored stored) {
        PlanetLayoutDto layout = planetsApi.parseLayout(stored.layoutJson());
        List<PlanetPin> pins = layout.pins() == null ? List.of()
                : layout.pins().stream().map(PlanetaryService::pin).toList();
        List<PlanetRoute> routes = layout.routes() == null ? List.of() : layout.routes().stream()
                .map(route -> new PlanetRoute(route.routeId(), route.sourcePinId(), route.destinationPinId(),
                        route.contentTypeId(), (long) Math.floor(route.quantity())))
                .toList();
        return new PlanetColony(stored.characterId(), stored.characterName(), stored.planetId(),
                stored.planetName(), stored.planetType(), stored.systemId(), stored.systemName(),
                stored.security(), stored.upgradeLevel(), instant(stored.lastUpdate()), pins, routes);
    }

    public PlanetCatalog catalog() {
        return catalogService.catalog();
    }

    public Map<Integer, Double> prices() {
        return priceService.getUnitPrices();
    }

    public Map<String, String> alerts(long characterId, Instant now) {
        PlanetCatalog catalog = catalogService.catalog();
        Map<String, String> alerts = new LinkedHashMap<>();
        List<PlanetColony> theirs = planetColonyDao.list().stream()
                .filter(stored -> stored.characterId() == characterId)
                .map(this::colony)
                .toList();
        for (PlanetColony colony : theirs) {
            for (PlanetReport.Problem problem : PlanetReport.problems(colony, catalog, now)) {
                PlanetReport.Urgency urgency = problem.urgency(now);
                if (urgency == PlanetReport.Urgency.LATER) {
                    continue;
                }
                String key = colony.planetId() + ":" + problem.kind() + ":" + problem.typeId() + ":" + urgency
                        + (problem.kind() == PlanetReport.Kind.EXTRACTOR_ENDS ? ":" + problem.at() : "");
                alerts.put(key, colony.characterName() + ": " + PlanetReport.colonyName(colony) + " - "
                        + PlanetReport.describe(problem, catalog, now));
            }
        }
        return alerts;
    }

    private String planetName(long planetId) {
        try {
            return celestialNameService.planet(planetId).orElse(null);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Couldn't look up the name of planet " + planetId, e);
            return null;
        }
    }

    private static void collectTypes(PlanetLayoutDto layout, PlanetCatalog catalog, Set<Integer> typeIds) {
        if (layout.pins() == null) {
            return;
        }
        for (PlanetLayoutDto.Pin dto : layout.pins()) {
            PlanetPin pin = pin(dto);
            typeIds.addAll(pin.contents().keySet());
            if (pin.extractor() != null) {
                typeIds.add(pin.extractor().productTypeId());
            }
            PlanetSchematic schematic = catalog.schematic(pin.schematicId());
            if (schematic != null) {
                typeIds.add(schematic.outputTypeId());
                typeIds.addAll(schematic.inputs().keySet());
            }
        }
    }

    private static PlanetPin pin(PlanetLayoutDto.Pin dto) {
        Map<Integer, Long> contents = new HashMap<>();
        if (dto.contents() != null) {
            dto.contents().forEach(content -> contents.merge(content.typeId(), content.amount(), Long::sum));
        }
        Integer schematicId = dto.factory() != null && dto.factory().schematicId() != null
                ? dto.factory().schematicId() : dto.schematicId();
        PlanetPin.Program program = null;
        PlanetLayoutDto.Extractor extractor = dto.extractor();
        if (extractor != null && extractor.cycleTime() != null && extractor.cycleTime() > 0
                && extractor.productTypeId() != null && extractor.quantityPerCycle() != null) {
            program = new PlanetPin.Program(extractor.cycleTime(), extractor.productTypeId(),
                    extractor.quantityPerCycle(), extractor.heads() == null ? 0 : extractor.heads().size());
        }
        return new PlanetPin(dto.pinId(), dto.typeId(), contents, instant(dto.installTime()),
                instant(dto.expiryTime()), instant(dto.lastCycleStart()), schematicId, program);
    }

    private static Instant instant(String text) {
        return DateUtil.parseInstant(text).orElse(null);
    }
}
