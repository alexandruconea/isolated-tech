package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.AcceleratorDao;
import com.evefarm.db.dao.ImplantBonusDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.SkillCatalogDao;
import com.evefarm.esi.EsiException;
import com.evefarm.esi.SkillCatalogApi;
import com.evefarm.esi.dto.TypeDetailsDto;
import com.evefarm.esi.dto.TypeGroupDto;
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
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkillCatalogServiceTest {

    private final SkillCatalogApi api = mock(SkillCatalogApi.class);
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
        service = new SkillCatalogService(api, skills, new ImplantBonusDao(database), accelerators, settings);
        when(api.listGroupIds(anyInt())).thenThrow(new EsiException(503, "down"));
        when(api.getGroup(anyInt())).thenThrow(new EsiException(503, "down"));
    }

    private static TypeDetailsDto.DogmaAttribute attribute(int id, double value) {
        return new TypeDetailsDto.DogmaAttribute(id, value);
    }

    @Test
    void aSkillIsReadFromItsDogmaAttributes() {
        TypeDetailsDto type = new TypeDetailsDto(3304, "Medium Hybrid Turret",
                "Operation of <b>medium</b> hybrid turrets.<br>5% bonus.", true, null, List.of(
                attribute(275, 3), attribute(180, 167), attribute(181, 168),
                attribute(182, 3301), attribute(277, 3), attribute(183, 3300), attribute(278, 2)));

        SkillInfo skill = SkillCatalogService.toSkill(type, "Gunnery");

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

        service.refreshIfStale();
        service.refreshIfStale();

        assertEquals(Map.of(3300, gunnery), service.catalog());
        verify(api, times(1)).listGroupIds(anyInt());
        assertEquals(List.of(accelerator), service.accelerators());
        assertEquals(List.of(accelerator), service.accelerators());
        verify(api, times(1)).getGroup(anyInt());
    }

    @Test
    void withoutAnyListTheFailureIsReported() {
        assertThrows(EsiException.class, service::refreshIfStale);
        assertThrows(EsiException.class, service::accelerators);
    }

    @Test
    void anImplantGivesItsAttributeBonuses() {
        assertEquals(new CharacterAttributes(0, 4, 0, 0, 0),
                SkillCatalogService.bonusOf(Map.of(176, 4.0, 1083, 0.0)));
    }

    private void has(TypeDetailsDto type) {
        doReturn(type).when(api).getType(type.typeId());
    }

    private static TypeDetailsDto type(int typeId, String name, boolean published,
                                       TypeDetailsDto.DogmaAttribute... attributes) {
        return new TypeDetailsDto(typeId, name, "", published, null, List.of(attributes));
    }

    @Test
    void thePublishedSkillsOfThePublishedGroupsAreImportedOnce() {
        doReturn(List.of(255, 505)).when(api).listGroupIds(16);
        doReturn(new TypeGroupDto("Gunnery", true, List.of(3300, 3301, 99))).when(api).getGroup(255);
        doReturn(new TypeGroupDto("Fake Skills", false, List.of(98))).when(api).getGroup(505);
        has(type(3300, "Gunnery", true, attribute(275, 1), attribute(180, 167), attribute(181, 168)));
        has(type(3301, "Small Hybrid Turret", true, attribute(275, 1), attribute(182, 3300), attribute(277, 1)));
        has(type(99, "Never released", false));

        service.refreshIfStale();
        service.refreshIfStale();

        assertEquals(Map.of(3300, new SkillInfo(3300, "Gunnery", "Gunnery", "", 1, CharacterAttributes.PERCEPTION,
                        CharacterAttributes.WILLPOWER, List.of()),
                3301, new SkillInfo(3301, "Small Hybrid Turret", "Gunnery", "", 1, null, null,
                        List.of(new SkillRequirement(3300, 1)))), service.catalog());
        assertEquals(service.catalog(), skills.loadAll());
        verify(api, times(1)).listGroupIds(16);
        verify(api, never()).getType(98);
    }

    @Test
    void onlyTheAcceleratorsThatRaiseEveryAttributeTheSameAreKept() {
        doReturn(new TypeGroupDto("Booster", true, List.of(1, 2, 3, 4, 5))).when(api).getGroup(303);
        when(api.resolveNames(List.of(1, 2, 3, 4, 5))).thenReturn(Map.of(1, "Basic Cerebral Accelerator",
                2, "Expired Basic Cerebral Accelerator", 3, "Quafe Zero Classic",
                4, "Test Cerebral Accelerator", 5, "Uneven Cerebral Accelerator"));
        TypeDetailsDto.DogmaAttribute day = attribute(330, 86_400_000);
        has(type(1, "Basic Cerebral Accelerator", true, attribute(175, 6), attribute(176, 6), attribute(177, 6),
                attribute(178, 6), attribute(179, 6), day));
        has(type(4, "Test Cerebral Accelerator", false, attribute(175, 6), attribute(176, 6), attribute(177, 6),
                attribute(178, 6), attribute(179, 6), day));
        has(type(5, "Uneven Cerebral Accelerator", true, attribute(175, 6), attribute(176, 3), day));

        assertEquals(List.of(new Accelerator(1, "Basic Cerebral Accelerator", 6, 24)), service.accelerators());
        assertEquals(List.of(new Accelerator(1, "Basic Cerebral Accelerator", 6, 24)), service.accelerators());

        verify(api, times(1)).getGroup(303);
        verify(api, never()).getType(2);
        verify(api, never()).getType(3);
    }

    @Test
    void theBonusOfAnImplantIsAskedForOnlyOnce() {
        has(type(9941, "Memory Augmentation - Basic", true, attribute(177, 3)));
        has(type(9942, "Neural Boost - Basic", true, attribute(179, 3)));

        CharacterAttributes both = service.implantBonus(List.of(9941, 9942));
        CharacterAttributes one = service.implantBonus(List.of(9941));

        assertEquals(new CharacterAttributes(0, 0, 3, 0, 3), both);
        assertEquals(new CharacterAttributes(0, 0, 3, 0, 0), one);
        assertEquals(CharacterAttributes.NONE, service.implantBonus(List.of()));
        verify(api, times(1)).getType(9941);
    }

    @Test
    void theSkillsForAListOfItemsAreFoundAndTheNamesNobodyKnowsAreReported() {
        when(api.resolveTypeIds(List.of("Rifter", "Riftr"))).thenReturn(Map.of("rifter", 587));
        has(type(587, "Rifter", true, attribute(182, 3329), attribute(277, 1)));

        SkillCatalogService.ItemRequirements found = service.requirementsOfItems(List.of("Rifter", "Riftr"));

        assertEquals(List.of(new SkillRequirement(3329, 1)), found.requirements());
        assertEquals(List.of("Riftr"), found.unknownNames());
    }
}
