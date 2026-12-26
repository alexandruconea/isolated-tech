package com.evefarm.service;

import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.JumpShipDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.SkillCatalogApi;
import com.evefarm.esi.dto.TypeDetailsDto;
import com.evefarm.esi.dto.TypeGroupDto;
import com.evefarm.model.JumpPilot;
import com.evefarm.model.JumpShip;
import com.evefarm.util.Parallel;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public final class JumpService {

    private static final Logger LOG = Logger.getLogger(JumpService.class.getName());
    private static final int SHIP_CATEGORY_ID = 6;
    private static final int PARALLEL_DOWNLOADS = 8;
    private static final int LOW_SLOTS = 12;
    private static final int FUEL_TYPE = 866;
    private static final int RANGE = 867;
    private static final int FUEL_PER_LIGHT_YEAR = 868;
    private static final int FUEL_PERCENT_PER_LEVEL = 1312;
    private static final int FUEL_BAY = 1549;
    private static final int BANNED_IN_HIGH_SECURITY = 1970;
    private static final int FATIGUE_SHARE = 1971;

    private final SkillCatalogApi api;
    private final JumpShipDao jumpShipDao;
    private final CharacterService characterService;
    private final CharacterSkillDao characterSkillDao;
    private final PriceService priceService;
    private final CatalogRefresh refresh;
    private volatile List<JumpShip> ships;

    public JumpService(SkillCatalogApi api, JumpShipDao jumpShipDao, SettingsDao settingsDao,
                       CharacterService characterService, CharacterSkillDao characterSkillDao,
                       PriceService priceService) {
        this(api, jumpShipDao, settingsDao, characterService, characterSkillDao, priceService, Clock.systemUTC());
    }

    JumpService(SkillCatalogApi api, JumpShipDao jumpShipDao, SettingsDao settingsDao,
                CharacterService characterService, CharacterSkillDao characterSkillDao, PriceService priceService,
                Clock clock) {
        this.api = api;
        this.jumpShipDao = jumpShipDao;
        this.characterService = characterService;
        this.characterSkillDao = characterSkillDao;
        this.priceService = priceService;
        this.refresh = new CatalogRefresh(settingsDao, SettingsDao.JUMP_SHIPS_IMPORTED_AT,
                "the ships with a jump drive", clock);
    }

    public List<JumpShip> savedShips() {
        List<JumpShip> known = ships;
        if (known == null) {
            known = jumpShipDao.list();
            ships = known;
        }
        return known;
    }

    public Optional<List<JumpShip>> refreshIfStale() {
        return refresh.ifDue(() -> !savedShips().isEmpty(), this::download) ? Optional.of(savedShips())
                : Optional.empty();
    }

    private void download() {
        Map<Integer, JumpShip.Fuel> fuels = new ConcurrentHashMap<>();
        List<JumpShip> downloaded;
        try {
            downloaded = Parallel.map(api.listGroupIds(SHIP_CATEGORY_ID), PARALLEL_DOWNLOADS,
                    groupId -> shipsOf(groupId, fuels)).stream().flatMap(List::stream).toList();
        } catch (RuntimeException e) {
            throw new IllegalStateException("Couldn't download the ships with a jump drive", e);
        }
        if (downloaded.isEmpty()) {
            throw new IllegalStateException("EVE returned no ships with a jump drive");
        }
        jumpShipDao.replaceAll(downloaded);
        ships = jumpShipDao.list();
        LOG.info("Imported " + ships.size() + " ships with a jump drive");
    }

    private List<JumpShip> shipsOf(int groupId, Map<Integer, JumpShip.Fuel> fuels) {
        TypeGroupDto group = api.getGroup(groupId);
        List<JumpShip> ships = new ArrayList<>();
        for (int typeId : group.types() == null ? List.<Integer>of() : group.types()) {
            TypeDetailsDto type = api.getType(typeId);
            if (!Boolean.TRUE.equals(type.published())) {
                continue;
            }
            Map<Integer, Double> attributes = type.attributes();
            if (attributes.getOrDefault(RANGE, 0.0) <= 0) {
                return List.of();
            }
            int fuelType = (int) Math.round(attributes.getOrDefault(FUEL_TYPE, 0.0));
            ships.add(ship(type, groupId, group.name(), fuels.computeIfAbsent(fuelType, this::fuel)));
        }
        return ships;
    }

    private JumpShip.Fuel fuel(int typeId) {
        TypeDetailsDto fuel = api.getType(typeId);
        return new JumpShip.Fuel(typeId, fuel.name(), fuel.volume() == null ? 0 : fuel.volume());
    }

    private static JumpShip ship(TypeDetailsDto type, int groupId, String group, JumpShip.Fuel fuel) {
        Map<Integer, Double> attributes = type.attributes();
        return new JumpShip(type.typeId(), type.name(), groupId, group, attributes.get(RANGE), fuel,
                attributes.getOrDefault(FUEL_PER_LIGHT_YEAR, 0.0),
                -attributes.getOrDefault(FUEL_PERCENT_PER_LEVEL, 0.0) / 100,
                attributes.getOrDefault(FUEL_BAY, 0.0), attributes.getOrDefault(FATIGUE_SHARE, 1.0),
                (int) Math.round(attributes.getOrDefault(LOW_SLOTS, 0.0)),
                attributes.getOrDefault(BANNED_IN_HIGH_SECURITY, 0.0) == 0,
                SkillCatalogService.requirementsOf(attributes));
    }

    public List<JumpPilot> pilots() {
        Map<Long, Map<Integer, Integer>> levels = characterSkillDao.activeLevels();
        return characterService.listCharactersMainFirst().stream().map(character -> new JumpPilot(
                character.characterId(), character.characterName(),
                levels.getOrDefault(character.characterId(), Map.of()))).toList();
    }

    public Map<Integer, Double> fuelPrices() {
        Set<Integer> fuels = savedShips().stream().map(ship -> ship.fuel().typeId()).collect(Collectors.toSet());
        priceService.ensureFreshPrices(fuels);
        Map<Integer, Double> prices = new HashMap<>();
        fuels.forEach(fuel -> priceService.getUnitPrice(fuel).ifPresent(price -> prices.put(fuel, price)));
        return prices;
    }
}
