package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterCloneDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.CharacterClones;
import com.evefarm.model.CharacterClones.Clone;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.OreFixture;
import com.evefarm.model.Refinery;
import com.evefarm.model.Refinery.Implant;
import com.evefarm.model.Refinery.Location;
import com.evefarm.model.Refinery.Rig;
import com.evefarm.model.RefiningSetup;
import com.evefarm.service.RefiningService.Refiner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RefiningServiceTest {

    private static final long RAND = 1;
    private static final long MIA = 2;

    private final CharacterService characters = mock(CharacterService.class);
    private final CharacterSkillDao skills = mock(CharacterSkillDao.class);
    private final CharacterCloneDao clones = mock(CharacterCloneDao.class);
    private SettingsDao settings;
    private RefiningService service;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        service = new RefiningService(settings, characters, skills, clones);
        when(characters.listCharactersMainFirst()).thenReturn(List.of(
                new EveCharacter(RAND, "Rand", List.of(), Instant.EPOCH),
                new EveCharacter(MIA, "Mia", List.of(), Instant.EPOCH)));
        when(skills.activeLevels()).thenReturn(Map.of(RAND, Map.of(Refining.REPROCESSING, 4)));
        when(skills.find(RAND)).thenReturn(Optional.of(new CharacterSkills(RAND, List.of(), null, List.of(27175, 9),
                0, 0, null, null, null, null)));
        when(clones.find(RAND)).thenReturn(Optional.of(new CharacterClones(RAND, null, null, Instant.EPOCH,
                List.of(new Clone(5, null, "", List.of(27169))))));
    }

    private static RefiningSetup workedOut(Long characterId) {
        return new RefiningSetup(true, 0.7, 0.8, characterId, Implant.RX_802, Refinery.TATARA, Location.LOW, Rig.T1,
                Rig.NONE, Rig.T2, 0.01);
    }

    @Test
    void theFirstTimeTheYieldIsTheOneOfTheLedger() {
        assertEquals(RefiningSetup.BEST_YIELD, service.setup().fixedYield(), 1e-9);
        assertEquals(RefiningSetup.BEST_GAS_YIELD, service.setup().fixedGasYield(), 1e-9);
        settings.set(SettingsDao.MINING_REFINE_RATE, "72.5");
        assertEquals(0.725, service.setup().fixedYield(), 1e-9);
        assertFalse(service.setup().workedOut());
    }

    @Test
    void whatIsSetIsReadBack() {
        service.save(workedOut(RAND));
        assertEquals(workedOut(RAND), service.setup());
        settings.set(SettingsDao.REFINING_SETUP, "{\"workedOut\":");
        assertFalse(service.setup().workedOut(), "a damaged setup is started over");
    }

    @Test
    void theSkillsAreThoseOfTheChosenCharacter() {
        double rand = service.refining(workedOut(RAND)).yieldOf(OreFixture.VELDSPAR);
        double everything = service.refining(workedOut(null)).yieldOf(OreFixture.VELDSPAR);
        double nothing = service.refining(workedOut(MIA)).yieldOf(OreFixture.VELDSPAR);
        assertEquals(everything / (1.15 * 1.10 * 1.10) * 1.12, rand, 1e-9);
        assertEquals(everything / (1.15 * 1.10 * 1.10), nothing, 1e-9);
    }

    @Test
    void theBestImplantIsFoundInTheHeadOrInAClone() {
        assertEquals(Implant.RX_802, service.implant(RAND));
        assertEquals(Implant.NONE, service.implant(MIA));
    }

    @Test
    void everyCharacterWithKnownSkillsIsCompared() {
        List<Refiner> refiners = service.refiners(workedOut(null));

        assertEquals(List.of("All skills at V", "Rand"), refiners.stream().map(Refiner::name).toList());
        assertEquals(5, refiners.getFirst().reprocessing());
        assertEquals(Implant.RX_804, refiners.getFirst().implant());
        assertEquals(4, refiners.get(1).reprocessing());
        assertEquals(0, refiners.get(1).efficiency());
        assertEquals(Implant.RX_802, refiners.get(1).implant());
        assertTrue(RefiningGroup.SIMPLE.yieldIn(refiners.getFirst().refining())
                > RefiningGroup.SIMPLE.yieldIn(refiners.get(1).refining()));
    }

    @Test
    void everyGroupSaysWhichOresItRefines() {
        for (RefiningGroup group : RefiningGroup.values()) {
            assertFalse(group.ores().isBlank(), group::name);
        }
        assertTrue(RefiningGroup.SIMPLE.ores().contains("Veldspar"));
        assertEquals("Mercoxit", RefiningGroup.MERCOXIT.ores());
        Refining refining = service.refining(workedOut(null));
        assertEquals(refining.gasYield(), RefiningGroup.GAS.yieldIn(refining));
        assertEquals(refining.yieldOf(OreFixture.CLEAR_ICICLE), RefiningGroup.ICE.yieldIn(refining), 1e-9);
        assertEquals(refining.yieldOf(OreFixture.ZEOLITES), RefiningGroup.UBIQUITOUS.yieldIn(refining), 1e-9);
    }
}
