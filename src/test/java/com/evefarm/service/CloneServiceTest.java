package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterCloneDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.esi.ClonesApi;
import com.evefarm.esi.SkillCatalogApi;
import com.evefarm.esi.dto.CharacterClonesDto;
import com.evefarm.esi.dto.TypeDetailsDto;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.OwnedSkill;
import com.evefarm.model.SkillInfo;
import com.evefarm.model.TypeInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CloneServiceTest {

    private static final long PILOT = 42L;
    private static final long JITA = 60_003_760L;
    private static final long AMARR = 60_008_494L;
    private static final int SYNCHRONIZING = 33_399;
    private static final int OCULAR = 9899;
    private static final int MEMORY = 9941;
    private static final EveCharacter CHARACTER = new EveCharacter(PILOT, "Pilot", List.of(), Instant.EPOCH);

    private Database database;
    private LocationCacheDao places;
    private CharacterSkillDao skills;
    private ClonesApi api;
    private SkillCatalogApi types;
    private LocationNameCacheService locationNames;
    private CloneService service;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, "Pilot", List.of(), "a");
        places = new LocationCacheDao(database);
        skills = new CharacterSkillDao(database);
        api = mock(ClonesApi.class);
        types = mock(SkillCatalogApi.class);
        locationNames = mock(LocationNameCacheService.class);
        SkillCatalogService catalog = mock(SkillCatalogService.class);
        when(catalog.catalog()).thenReturn(Map.of(SYNCHRONIZING, new SkillInfo(SYNCHRONIZING,
                "Infomorph Synchronizing", "Neural Enhancement", "", 2, "Willpower", "Charisma", List.of())));
        TypeNameCacheService typeNames = mock(TypeNameCacheService.class);
        when(typeNames.resolveType(OCULAR)).thenReturn(new TypeInfo(OCULAR, "Ocular Filter - Basic", "", "", 1));
        when(typeNames.resolveType(MEMORY)).thenReturn(new TypeInfo(MEMORY, "Memory Augmentation - Basic", "", "", 1));
        PriceService prices = mock(PriceService.class);
        when(prices.getUnitPrice(OCULAR)).thenReturn(OptionalDouble.of(1_000_000));
        when(prices.getUnitPrice(MEMORY)).thenReturn(OptionalDouble.of(2_000_000));
        service = new CloneService(api, new CharacterCloneDao(database), skills, catalog, types, locationNames,
                places, typeNames, prices);
        slot(OCULAR, 1);
        slot(MEMORY, 2);
    }

    private void slot(int typeId, int slot) {
        when(types.getType(typeId)).thenReturn(new TypeDetailsDto(typeId, "", "", true, 1.0,
                List.of(new TypeDetailsDto.DogmaAttribute(331, slot))));
    }

    private void eveSays(String lastJump, CharacterClonesDto.JumpClone... jumpClones) {
        when(api.getClones(PILOT, "token")).thenReturn(new CharacterClonesDto(
                new CharacterClonesDto.HomeLocation(JITA), lastJump, List.of(jumpClones)));
    }

    private CloneService.Overview overview() {
        return service.overviews(List.of(CHARACTER)).getFirst();
    }

    @Test
    void theClonesReadFromEveComeBackWithPlacesNamesAndSlots() {
        places.upsert(JITA, "Jita IV - Moon 4", "station", 30_000_142L);
        places.upsert(AMARR, "Amarr VIII (Oris)", "station", 30_002_187L);
        eveSays(null,
                new CharacterClonesDto.JumpClone(8, JITA, null, List.of()),
                new CharacterClonesDto.JumpClone(7, AMARR, " PvP ", List.of(MEMORY, OCULAR)));

        service.refresh(PILOT, "token", List.of(OCULAR));
        service.refresh(PILOT, "token", List.of(OCULAR));

        CloneService.Overview read = overview();
        assertEquals("Jita IV - Moon 4", read.home());
        assertNull(read.readyAt());
        assertEquals(List.of("Ocular Filter - Basic"),
                read.current().implants().stream().map(CloneService.Implant::name).toList());
        assertEquals(List.of("Amarr VIII (Oris)", "Jita IV - Moon 4"),
                read.jumpClones().stream().map(CloneService.CloneView::location).toList());
        CloneService.CloneView amarr = read.jumpClones().getFirst();
        assertEquals("PvP", amarr.name());
        assertEquals(List.of(1, 2), amarr.implants().stream().map(CloneService.Implant::slot).toList());
        assertEquals(3_000_000, amarr.value(), 1e-9);
        verify(locationNames, times(2)).resolveLocations(Set.of(JITA, AMARR), PILOT, "token");
        verify(types, times(1)).getType(OCULAR);
    }

    @Test
    void infomorphSynchronizingShortensTheWaitBetweenJumps() {
        eveSays("2026-12-24T10:00:00Z");
        service.refresh(PILOT, "token", List.of());

        assertEquals(Instant.parse("2026-12-25T10:00:00Z"), overview().readyAt());

        skills.save(new CharacterSkills(PILOT, List.of(new OwnedSkill(SYNCHRONIZING, 1_000, 4, 3)),
                new CharacterAttributes(17, 27, 21, 17, 17), List.of(), 1_000, 0, 0, null, null,
                "2026-12-25T00:00:00Z"));

        assertEquals(Instant.parse("2026-12-25T07:00:00Z"), overview().readyAt());
    }

    @Test
    void aPlaceWithoutANameShowsItsNumber() {
        eveSays(null, new CharacterClonesDto.JumpClone(7, 1_030_000_000_000L, null, null));

        service.refresh(PILOT, "token", null);

        CloneService.Overview read = overview();
        assertEquals("Location #1030000000000", read.jumpClones().getFirst().location());
        assertEquals(List.of(), read.jumpClones().getFirst().implants());
        assertEquals(List.of(), read.current().implants());
    }
}
