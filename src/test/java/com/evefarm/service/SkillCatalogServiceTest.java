package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.AcceleratorDao;
import com.evefarm.db.dao.ImplantBonusDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.SkillCatalogDao;
import com.evefarm.esi.SdeFixture;
import com.evefarm.esi.UniverseApi;
import com.evefarm.esi.dto.SdeGroupDto;
import com.evefarm.esi.dto.SdeTypeDto;
import com.evefarm.model.Accelerator;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.SkillInfo;
import com.evefarm.model.SkillRequirement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkillCatalogServiceTest {

    private static final int GUNNERY_GROUP = 255;
    private static final int BOOSTERS = 303;
    private static final Map<Integer, Double> SIX_FOR_A_DAY = Map.of(175, 6.0, 176, 6.0, 177, 6.0, 178, 6.0, 179, 6.0,
            330, 86_400_000.0);

    private final SdeFixture sde = new SdeFixture();
    private final UniverseApi universe = mock(UniverseApi.class);
    private SettingsDao settings;
    private SkillCatalogDao skills;
    private AcceleratorDao accelerators;
    private SkillCatalogService service;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        skills = new SkillCatalogDao(database);
        accelerators = new AcceleratorDao(database);
        service = new SkillCatalogService(sde.api, universe, skills, new ImplantBonusDao(database), accelerators,
                settings);
        sde.group(GUNNERY_GROUP, "Gunnery", 16, true).group(BOOSTERS, "Booster", 20, true);
    }

    private void theStaticDataIsDown() {
        doThrow(new IllegalStateException("EVE's static data answered HTTP 503")).when(sde.api)
                .attributesOfTypesWith(anyInt());
    }

    @Test
    void aSkillIsReadFromItsDogmaAttributes() {
        SkillInfo skill = SkillCatalogService.toSkill(new PublishedItem(
                new SdeTypeDto(3304, "Medium Hybrid Turret",
                        "Operation of <b>medium</b> hybrid turrets.<br>5% bonus.", GUNNERY_GROUP, true, 0.01),
                new SdeGroupDto(GUNNERY_GROUP, "Gunnery", 16, true),
                Map.of(275, 3.0, 180, 167.0, 181, 168.0, 182, 3301.0, 277, 3.0, 183, 3300.0, 278, 2.0)));

        assertEquals("Gunnery", skill.groupName());
        assertEquals(3, skill.rank());
        assertEquals(CharacterAttributes.PERCEPTION, skill.primaryAttribute());
        assertEquals(CharacterAttributes.WILLPOWER, skill.secondaryAttribute());
        assertEquals(List.of(new SkillRequirement(3301, 3), new SkillRequirement(3300, 2)), skill.requirements());
        assertEquals("Operation of medium hybrid turrets.\n5% bonus.", skill.description());
    }

    @Test
    void theOldListsAreUsedWhenTheNewOnesCantBeDownloaded() {
        SkillInfo gunnery = new SkillInfo(3300, "Gunnery", "Gunnery", "", 1, CharacterAttributes.PERCEPTION,
                CharacterAttributes.WILLPOWER, List.of());
        Accelerator accelerator = new Accelerator(1, "Basic Cerebral Accelerator", 6, 24);
        skills.replaceAll(List.of(gunnery));
        accelerators.replaceCatalog(List.of(accelerator));
        String longAgo = Instant.now().minus(Duration.ofDays(40)).toString();
        settings.set(SettingsDao.SKILL_CATALOG_IMPORTED_AT, longAgo);
        settings.set(SettingsDao.ACCELERATOR_CATALOG_IMPORTED_AT, longAgo);
        theStaticDataIsDown();

        service.refreshIfStale();
        service.refreshIfStale();

        assertEquals(Map.of(3300, gunnery), service.catalog());
        verify(sde.api, times(1)).attributesOfTypesWith(275);
        assertEquals(List.of(accelerator), service.accelerators());
        assertEquals(List.of(accelerator), service.accelerators());
        verify(sde.api, times(1)).attributesOfTypesWith(330);
    }

    @Test
    void withoutAnyListTheFailureIsReported() {
        assertEquals("EVE returned no skills",
                assertThrows(IllegalStateException.class, service::refreshIfStale).getMessage());
        theStaticDataIsDown();

        assertThrows(IllegalStateException.class, service::refreshIfStale);
        assertThrows(IllegalStateException.class, service::accelerators);
    }

    @Test
    void anImplantGivesItsAttributeBonuses() {
        assertEquals(new CharacterAttributes(0, 4, 0, 0, 0),
                SkillCatalogService.bonusOf(Map.of(176, 4.0, 1083, 0.0)));
    }

    @Test
    void thePublishedSkillsOfThePublishedGroupsAreImportedOnce() {
        sde.group(505, "Fake Skills", 16, false).group(1220, "Skill books of old", 17, true)
                .type(3300, "Gunnery", GUNNERY_GROUP, Map.of(275, 1.0, 180, 167.0, 181, 168.0))
                .type(3301, "Small Hybrid Turret", GUNNERY_GROUP, Map.of(275, 1.0, 182, 3300.0, 277, 1.0))
                .type(new SdeTypeDto(99, "Never released", "", GUNNERY_GROUP, false, 0), Map.of(275, 1.0))
                .type(98, "Fake", 505, Map.of(275, 1.0))
                .type(97, "Not a skill", 1220, Map.of(275, 1.0))
                .type(587, "Rifter", 25, Map.of(9, 350.0));

        service.refreshIfStale();
        service.refreshIfStale();

        assertEquals(Map.of(3300, new SkillInfo(3300, "Gunnery", "Gunnery", "", 1, CharacterAttributes.PERCEPTION,
                        CharacterAttributes.WILLPOWER, List.of()),
                3301, new SkillInfo(3301, "Small Hybrid Turret", "Gunnery", "", 1, null, null,
                        List.of(new SkillRequirement(3300, 1)))), service.catalog());
        assertEquals(service.catalog(), skills.loadAll());
        verify(sde.api, times(1)).attributesOfTypesWith(275);
        verify(sde.api, never()).type(587);
    }

    @Test
    void onlyTheAcceleratorsThatRaiseEveryAttributeTheSameAreKept() {
        sde.group(304, "Something else", 20, true)
                .type(1, "Basic Cerebral Accelerator", BOOSTERS, SIX_FOR_A_DAY)
                .type(2, "Expired Basic Cerebral Accelerator", BOOSTERS, SIX_FOR_A_DAY)
                .type(3, "Quafe Zero Classic", BOOSTERS, Map.of(330, 3_600_000.0))
                .type(new SdeTypeDto(4, "Test Cerebral Accelerator", "", BOOSTERS, false, 1), SIX_FOR_A_DAY)
                .type(5, "Uneven Cerebral Accelerator", BOOSTERS, Map.of(175, 6.0, 176, 3.0, 330, 86_400_000.0))
                .type(6, "All-round Boost", BOOSTERS, SIX_FOR_A_DAY)
                .type(7, "Cerebral Accelerator Crate", 304, SIX_FOR_A_DAY)
                .type(8, "Endless Cerebral Accelerator", BOOSTERS,
                        Map.of(175, 6.0, 176, 6.0, 177, 6.0, 178, 6.0, 179, 6.0, 330, 0.0));

        assertEquals(List.of(new Accelerator(1, "Basic Cerebral Accelerator", 6, 24)), service.accelerators());
        assertEquals(List.of(new Accelerator(1, "Basic Cerebral Accelerator", 6, 24)), service.accelerators());

        verify(sde.api, times(1)).attributesOfTypesWith(330);
        verify(sde.api, never()).type(3);
        verify(sde.api, never()).type(5);
    }

    @Test
    void theBonusOfAnImplantIsAskedForOnlyOnce() {
        sde.type(9941, "Memory Augmentation - Basic", 745, Map.of(177, 3.0))
                .type(9942, "Neural Boost - Basic", 745, Map.of(179, 3.0));

        CharacterAttributes both = service.implantBonus(List.of(9941, 9942));
        CharacterAttributes one = service.implantBonus(List.of(9941));

        assertEquals(new CharacterAttributes(0, 0, 3, 0, 3), both);
        assertEquals(new CharacterAttributes(0, 0, 3, 0, 0), one);
        assertEquals(CharacterAttributes.NONE, service.implantBonus(List.of()));
        verify(sde.api, times(1)).attributes(9941);
    }

    @Test
    void anImplantThatIsStillUnknownIsAskedForAgain() {
        assertEquals(CharacterAttributes.NONE, service.implantBonus(List.of(9941)));

        sde.type(9941, "Memory Augmentation - Basic", 745, Map.of(177, 3.0));

        assertEquals(new CharacterAttributes(0, 0, 3, 0, 0), service.implantBonus(List.of(9941)));
    }

    @Test
    void theSkillsForAListOfItemsAreFoundAndTheNamesNobodyKnowsAreReported() {
        when(universe.resolveTypeIds(List.of("Rifter", "Riftr"))).thenReturn(Map.of("rifter", 587));
        sde.type(587, "Rifter", 25, Map.of(182, 3329.0, 277, 1.0));

        SkillCatalogService.ItemRequirements found = service.requirementsOfItems(List.of("Rifter", "Riftr"));

        assertEquals(List.of(new SkillRequirement(3329, 1)), found.requirements());
        assertEquals(List.of("Riftr"), found.unknownNames());
    }
}
