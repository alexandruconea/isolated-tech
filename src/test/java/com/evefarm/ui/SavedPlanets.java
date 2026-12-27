package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.PlanetCatalogDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.StarMapDao;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.OwnedSkill;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.StarMap.Gate;
import com.evefarm.model.StarMap.Kind;
import com.evefarm.model.StarMap.Place;
import com.evefarm.model.StarSystem;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetFixtures;
import com.evefarm.service.PlanetPlanService;

import java.time.Instant;
import java.util.List;
import java.util.Map;

final class SavedPlanets {

    static final long PILOT = 42;
    static final long NOVICE = 43;
    static final long JITA = 30_000_142L;
    static final long PERIMETER = 30_000_144L;
    static final long MAURASI = 30_000_140L;
    static final long TAMA = 30_002_813L;
    static final Place KIMOTORO = new Place(Kind.CONSTELLATION, 20_000_020L, "Kimotoro", "");
    static final Place OKAKUOLA = new Place(Kind.CONSTELLATION, 20_000_412L, "Okakuola", "");
    static final PlanetCatalog CATALOG = PlanetFixtures.everyRecipe();
    static final PlanetChains CHAINS = new PlanetChains(CATALOG);
    private static final Map<Integer, Double> PRICE_BY_GROUP = Map.of(1042, 500.0, 1034, 9_000.0, 1040, 70_000.0,
            1041, 1_300_000.0);
    private static final double OF_THE_RAWS = 5;

    static AppContext open() {
        return SavedMarket.open(SavedPlanets::save);
    }

    static int id(String name) {
        return PlanetFixtures.typeId(CATALOG, name);
    }

    private static void save(Database database) {
        SettingsDao settings = new SettingsDao(database);
        new PlanetCatalogDao(database).replaceAll(CATALOG);
        settings.set(SettingsDao.PLANETARY_CATALOG_IMPORTED_AT, Instant.now().toString());
        new StarMapDao(database).replaceAll(List.of(
                        system(JITA, "Jita", 0.95, KIMOTORO, "The Forge"),
                        system(PERIMETER, "Perimeter", 0.95, KIMOTORO, "The Forge"),
                        system(MAURASI, "Maurasi", 0.9, KIMOTORO, "The Forge"),
                        system(TAMA, "Tama", 0.3, OKAKUOLA, "Black Rise")),
                List.of(new Gate(JITA, PERIMETER), new Gate(PERIMETER, JITA), new Gate(JITA, MAURASI),
                        new Gate(MAURASI, JITA), new Gate(MAURASI, TAMA), new Gate(TAMA, MAURASI)), List.of());
        settings.set(SettingsDao.STAR_MAP_IMPORTED_AT, Instant.now().toString());
        character(database, PILOT, "Pilot", 5, 5);
        character(database, NOVICE, "Novice", 1, 2);
        SavedMarket.prices(database, CATALOG.items().keySet(), typeId -> PRICE_BY_GROUP.getOrDefault(
                CATALOG.item(typeId).groupId(), OF_THE_RAWS));
    }

    private static StarSystem system(long id, String name, double security, Place constellation, String region) {
        return new StarSystem(id, name, security, constellation.id(), constellation.name(), 1, region, 0, 0, 0, 0, 0);
    }

    private static void character(Database database, long id, String name, int consolidation, int upgrades) {
        new CharacterDao(database).upsert(id, name, List.of(), "owner" + id);
        new CharacterSkillDao(database).save(new CharacterSkills(id, List.of(
                new OwnedSkill(PlanetPlanService.INTERPLANETARY_CONSOLIDATION, 0, consolidation, consolidation),
                new OwnedSkill(PlanetPlanService.COMMAND_CENTER_UPGRADES, 0, upgrades, upgrades)),
                new CharacterAttributes(20, 20, 20, 20, 20), List.of(), 0, 0, null, null, null,
                Instant.EPOCH.toString()));
    }

    private SavedPlanets() {
    }
}
