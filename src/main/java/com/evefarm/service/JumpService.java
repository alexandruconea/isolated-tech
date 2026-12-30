package com.evefarm.service;

import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.JumpShipDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.SdeApi;
import com.evefarm.esi.dto.SdeTypeDto;
import com.evefarm.model.JumpPilot;
import com.evefarm.model.JumpShip;
import com.evefarm.util.Parallel;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

    private final SdeApi sde;
    private final JumpShipDao jumpShipDao;
    private final CharacterService characterService;
    private final CharacterSkillDao characterSkillDao;
    private final PriceService priceService;
    private final CatalogRefresh refresh;
    private volatile List<JumpShip> ships;

    public JumpService(SdeApi sde, JumpShipDao jumpShipDao, SettingsDao settingsDao,
                       CharacterService characterService, CharacterSkillDao characterSkillDao,
                       PriceService priceService) {
        this(sde, jumpShipDao, settingsDao, characterService, characterSkillDao, priceService, Clock.systemUTC());
    }

    JumpService(SdeApi sde, JumpShipDao jumpShipDao, SettingsDao settingsDao, CharacterService characterService,
                CharacterSkillDao characterSkillDao, PriceService priceService, Clock clock) {
        this.sde = sde;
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
        List<JumpShip> downloaded;
        try {
            List<PublishedItem> found = PublishedItem.among(sde.attributesOfTypesWith(RANGE), sde).stream()
                    .filter(item -> item.group().categoryId() == SHIP_CATEGORY_ID && item.attribute(RANGE, 0) > 0)
                    .toList();
            Map<Integer, JumpShip.Fuel> fuels = Parallel.byItem(
                    found.stream().map(item -> item.whole(FUEL_TYPE, 0)).toList(), PARALLEL_DOWNLOADS, this::fuel);
            downloaded = found.stream().map(item -> ship(item, fuels.get(item.whole(FUEL_TYPE, 0)))).toList();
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

    private JumpShip.Fuel fuel(int typeId) {
        SdeTypeDto fuel = sde.type(typeId).orElseThrow(
                () -> new IllegalStateException("EVE's static data has no fuel " + typeId));
        return new JumpShip.Fuel(typeId, fuel.name(), fuel.volume());
    }

    private static JumpShip ship(PublishedItem item, JumpShip.Fuel fuel) {
        return new JumpShip(item.typeId(), item.name(), item.group().groupId(), item.group().name(),
                item.attribute(RANGE, 0), fuel, item.attribute(FUEL_PER_LIGHT_YEAR, 0),
                -item.attribute(FUEL_PERCENT_PER_LEVEL, 0) / 100, item.attribute(FUEL_BAY, 0),
                item.attribute(FATIGUE_SHARE, 1), item.whole(LOW_SLOTS, 0),
                item.attribute(BANNED_IN_HIGH_SECURITY, 0) == 0,
                SkillCatalogService.requirementsOf(item.attributes()));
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
