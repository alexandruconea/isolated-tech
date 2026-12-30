package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.JumpShipDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.SdeFixture;
import com.evefarm.esi.dto.SdeTypeDto;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.JumpPilot;
import com.evefarm.model.OwnedSkill;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;

import static com.evefarm.model.JumpShipFixture.ARCHON;
import static com.evefarm.model.JumpShipFixture.HELIUM;
import static com.evefarm.model.JumpShipFixture.NITROGEN;
import static com.evefarm.model.JumpShipFixture.RHEA;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JumpServiceTest {

    private static final Instant START = Instant.parse("2026-12-24T12:00:00Z");
    private static final Instant A_MONTH_LATER = START.plus(Duration.ofDays(31));
    private static final int SHIPS = 6;
    private static final int FRIGATES = 25;
    private static final int JUMP_RANGE = 867;
    private static final long HAULER = 90_000_001L;
    private static final long NEWCOMER = 90_000_002L;

    private final SdeFixture sde = new SdeFixture();
    private final PriceService prices = mock(PriceService.class);
    private final Clock clock = mock(Clock.class);
    private Database database;
    private JumpService service;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        now(START);
        archon(ARCHON.groupId());
        sde.group(FRIGATES, "Frigate", SHIPS, true).group(ARCHON.groupId(), ARCHON.group(), SHIPS, true)
                .group(RHEA.groupId(), RHEA.group(), SHIPS, true).group(1, "Structure", 65, true)
                .type(587, "Rifter", FRIGATES, Map.of(12, 3.0))
                .type(586, "Grounded", FRIGATES, Map.of(JUMP_RANGE, 0.0))
                .type(2, "Jump Bridge", 1, Map.of(JUMP_RANGE, 5.0))
                .type(new SdeTypeDto(3, "Archon Prototype", "", ARCHON.groupId(), false, 0), Map.of(JUMP_RANGE, 3.5))
                .type(RHEA.typeId(), "Rhea", RHEA.groupId(), Map.ofEntries(Map.entry(866, (double) NITROGEN.typeId()),
                        Map.entry(JUMP_RANGE, 5.0), Map.entry(868, 10_000.0), Map.entry(1312, -10.0),
                        Map.entry(1549, 12_000.0), Map.entry(1971, 0.1), Map.entry(12, 3.0), Map.entry(182, 20_526.0),
                        Map.entry(277, 4.0), Map.entry(183, 29_029.0), Map.entry(278, 1.0), Map.entry(184, 21_611.0),
                        Map.entry(279, 1.0)))
                .type(new SdeTypeDto(HELIUM.typeId(), HELIUM.name(), "", 423, true, HELIUM.volume()), Map.of())
                .type(new SdeTypeDto(NITROGEN.typeId(), NITROGEN.name(), "", 423, true, NITROGEN.volume()), Map.of());
        service = service();
    }

    private void archon(int groupId) {
        sde.type(ARCHON.typeId(), "Archon", groupId, Map.ofEntries(Map.entry(866, (double) HELIUM.typeId()),
                Map.entry(JUMP_RANGE, 3.5), Map.entry(868, 3_000.0), Map.entry(1549, 3_000.0), Map.entry(1970, 1.0),
                Map.entry(1971, 1.0), Map.entry(12, 7.0), Map.entry(182, 20_533.0), Map.entry(277, 1.0),
                Map.entry(183, 24_311.0), Map.entry(278, 1.0)));
    }

    private void now(Instant time) {
        when(clock.instant()).thenReturn(time);
    }

    private JumpService service() {
        SettingsDao settings = new SettingsDao(database);
        return new JumpService(sde.api, new JumpShipDao(database), settings,
                new CharacterService(null, new CharacterDao(database), settings), new CharacterSkillDao(database),
                prices, clock);
    }

    private void downloaded(int count) {
        verify(sde.api, times(count)).attributesOfTypesWith(JUMP_RANGE);
    }

    @Test
    void theShipsWithAJumpDriveComeFromEve() {
        assertEquals(Optional.of(List.of(RHEA, ARCHON)), service.refreshIfStale());

        assertEquals(List.of(RHEA, ARCHON), service.savedShips());
        verify(sde.api, never()).type(587);
    }

    @Test
    void theShipsAreDownloadedAgainOnlyAfterAMonth() {
        service.refreshIfStale();

        assertEquals(Optional.empty(), service().refreshIfStale());
        downloaded(1);
        now(A_MONTH_LATER);
        assertTrue(service.refreshIfStale().isPresent());
        downloaded(2);
    }

    @Test
    void theOldShipsAreUsedWhileTheNewOnesCantBeDownloaded() {
        service.refreshIfStale();
        doThrow(new IllegalStateException("EVE is down")).when(sde.api).group(RHEA.groupId());
        now(A_MONTH_LATER);

        assertEquals(Optional.empty(), service.refreshIfStale());
        assertEquals(Optional.empty(), service.refreshIfStale());
        downloaded(2);
        assertEquals(List.of(RHEA, ARCHON), service.savedShips());

        sde.group(RHEA.groupId(), RHEA.group(), 0, true);
        now(A_MONTH_LATER.plus(CatalogRefresh.RETRY_AFTER));
        assertEquals(Optional.of(List.of(ARCHON)), service.refreshIfStale());
    }

    @Test
    void withoutAnyShipsTheFailureIsReported() {
        sde.group(RHEA.groupId(), RHEA.group(), 0, true).group(ARCHON.groupId(), ARCHON.group(), 0, true);

        assertThrows(IllegalStateException.class, service::refreshIfStale);
        assertThrows(IllegalStateException.class, service::refreshIfStale);
        downloaded(2);
    }

    @Test
    void aShipWhoseFuelIsUnknownIsAFailureAndNotAShipWithoutFuel() {
        doReturn(Optional.empty()).when(sde.api).type(HELIUM.typeId());

        IllegalStateException failure = assertThrows(IllegalStateException.class, service::refreshIfStale);

        assertEquals("EVE's static data has no fuel " + HELIUM.typeId(), failure.getCause().getMessage());
    }

    @Test
    void everyCharacterComesWithTheLevelsTheyCanUseNow() {
        CharacterDao characters = new CharacterDao(database);
        characters.upsert(NEWCOMER, "Newcomer", List.of(), "owner");
        characters.upsert(HAULER, "Space Hauler", List.of(), "owner");
        new SettingsDao(database).set(SettingsDao.MAIN_CHARACTER_ID, String.valueOf(HAULER));
        new CharacterSkillDao(database).save(new CharacterSkills(HAULER, List.of(new OwnedSkill(20_526, 1, 5, 4),
                new OwnedSkill(21_611, 1, 5, 5), new OwnedSkill(21_610, 1, 4, 4), new OwnedSkill(29_029, 1, 3, 2)),
                CharacterAttributes.NONE, List.of(), 4, 0, null, null, null, START.toString()));

        List<JumpPilot> pilots = service.pilots();

        assertEquals(List.of("Space Hauler", "Newcomer"), pilots.stream().map(JumpPilot::name).toList());
        JumpPilot hauler = pilots.getFirst();
        assertEquals(Map.of(20_526, 4, 21_611, 5, 21_610, 4, 29_029, 2), hauler.levels());
        assertTrue(hauler.canFly(RHEA));
        assertFalse(hauler.canFly(ARCHON));
        assertFalse(pilots.getLast().hasSkills());
    }

    @Test
    void theFuelIsPricedLikeEverythingElse() {
        service.refreshIfStale();
        when(prices.getUnitPrice(HELIUM.typeId())).thenReturn(OptionalDouble.empty());
        when(prices.getUnitPrice(NITROGEN.typeId())).thenReturn(OptionalDouble.of(812.5));

        assertEquals(Map.of(NITROGEN.typeId(), 812.5), service.fuelPrices());
        verify(prices).ensureFreshPrices(Set.of(HELIUM.typeId(), NITROGEN.typeId()));
    }
}
