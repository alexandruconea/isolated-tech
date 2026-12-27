package com.evefarm.service;

import com.evefarm.auth.AuthService;
import com.evefarm.auth.OAuthConfig;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.AcceleratorDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.SkillPlanDao;
import com.evefarm.esi.ClonesApi;
import com.evefarm.esi.SkillsApi;
import com.evefarm.esi.dto.CharacterAttributesDto;
import com.evefarm.esi.dto.CharacterSkillsDto;
import com.evefarm.esi.dto.SkillQueueDto;
import com.evefarm.model.Accelerator;
import com.evefarm.model.CharacterAccelerator;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.OwnedSkill;
import com.evefarm.model.SkillPlan;
import com.evefarm.model.SkillPlanEntry;
import com.evefarm.model.SkillRequirement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkillServiceTest {

    private static final long PILOT = 2_124_165_849L;

    private final SkillsApi skillsApi = mock(SkillsApi.class);
    private final ClonesApi clonesApi = mock(ClonesApi.class);
    private final SkillCatalogService catalog = mock(SkillCatalogService.class);
    private final CloneService clones = mock(CloneService.class);
    private final Database database = new Database(":memory:");
    private SkillService service;

    @BeforeEach
    void setUp() {
        MigrationRunner.run(database);
        CharacterDao characters = new CharacterDao(database);
        characters.upsert(PILOT, "Malpais Legate", List.of(OAuthConfig.SKILL_QUEUE_SCOPE), null);
        characters.upsert(7, "Sabina Preda", List.of(), null);
        AuthService logins = mock(AuthService.class);
        when(logins.getValidAccessToken(anyLong())).thenReturn("token");
        service = new SkillService(logins, characters, skillsApi, clonesApi, catalog,
                new CharacterSkillDao(database), new SkillPlanDao(database), new AcceleratorDao(database), clones);
        when(clonesApi.listImplants(PILOT, "token")).thenReturn(List.of(9941));
        when(catalog.implantBonus(List.of(9941))).thenReturn(new CharacterAttributes(0, 0, 3, 0, 0));
        when(catalog.accelerators()).thenReturn(List.of(new Accelerator(55, "Basic Cerebral Accelerator", 6, 24)));
    }

    private void eveSays(int charisma, int intelligence, int memory, Long unallocated,
                         CharacterSkillsDto.Skill... skills) {
        when(skillsApi.getAttributes(PILOT, "token")).thenReturn(new CharacterAttributesDto(charisma, intelligence,
                memory, 20, 20, 2, "2026-01-02T03:04:05Z", "2027-01-02T03:04:05Z"));
        when(skillsApi.getSkills(PILOT, "token")).thenReturn(new CharacterSkillsDto(5_000_000, unallocated,
                skills.length == 0 ? null : List.of(skills)));
    }

    @Test
    void theQueueKeepsItsOrderAndDropsFinishedLevels() {
        Instant now = Instant.parse("2026-10-01T12:00:00Z");
        List<SkillQueueDto> queue = List.of(
                new SkillQueueDto(3301, 3, 2, "2026-10-03T00:00:00Z"),
                new SkillQueueDto(3300, 4, 0, "2026-10-01T08:00:00Z"),
                new SkillQueueDto(3300, 5, 1, "2026-10-02T00:00:00Z"),
                new SkillQueueDto(3449, 1, 3, null));

        assertEquals(List.of(new SkillRequirement(3300, 5), new SkillRequirement(3301, 3),
                new SkillRequirement(3449, 1)), SkillService.queuedLevels(queue, now));
    }

    @Test
    void theSkillsOfACharacterAreSavedAsEveGivesThem() {
        eveSays(19, 20, 23, 1_500L, new CharacterSkillsDto.Skill(3300, 256_000, 5, 4));

        service.refreshSkillsForCharacter(PILOT);

        CharacterSkills saved = service.skills(PILOT).orElseThrow();
        assertEquals(List.of(new OwnedSkill(3300, 256_000, 5, 4)), saved.skills());
        assertEquals(new CharacterAttributes(19, 20, 23, 20, 20), saved.attributes());
        assertEquals(List.of(9941), saved.implants());
        assertEquals(5_000_000, saved.totalSp());
        assertEquals(1_500, saved.unallocatedSp());
        assertEquals(2, saved.bonusRemaps());
        assertEquals("2026-01-02T03:04:05Z", saved.lastRemapDate());
        assertEquals("2027-01-02T03:04:05Z", saved.remapCooldownDate());
        verify(clones).refresh(PILOT, "token", List.of(9941));
    }

    @Test
    void aNewCharacterWithoutSkillsIsSavedToo() {
        eveSays(19, 20, 23, null);

        service.refreshSkillsForCharacter(PILOT);

        CharacterSkills saved = service.skills(PILOT).orElseThrow();
        assertEquals(List.of(), saved.skills());
        assertEquals(0, saved.unallocatedSp());
    }

    @Test
    void anAcceleratorIsNoticedFromTheAttributesAndForgottenWhenItEnds() {
        eveSays(25, 26, 29, 0L, new CharacterSkillsDto.Skill(AcceleratorTracking.BIOLOGY_SKILL_ID, 90_510, 4, 4));
        when(skillsApi.getAttributes(PILOT, "token")).thenReturn(new CharacterAttributesDto(25, 26, 29, 26, 26, 0,
                null, null));

        service.refreshSkillsForCharacter(PILOT);

        CharacterAccelerator tracked = service.accelerator(PILOT).orElseThrow();
        assertEquals("Basic Cerebral Accelerator", tracked.name());
        assertEquals(6, tracked.bonus());
        assertEquals(Duration.ofMinutes(Math.round(24 * 60 * 1.8)),
                Duration.between(tracked.firstSeen(), tracked.endsAt()), "Biology IV makes it last 80% longer");

        eveSays(19, 20, 23, 0L);
        service.refreshSkillsForCharacter(PILOT);
        assertEquals(Optional.empty(), service.accelerator(PILOT));
    }

    @Test
    void aCopiedPlanHasTheSameSkillsAndItsOwnLife() {
        SkillPlan plan = service.createPlan(PILOT, "Mining");
        List<SkillPlanEntry> entries = List.of(new SkillPlanEntry(3386, 5, false, null),
                new SkillPlanEntry(3387, 1, true, "after the first"));
        service.saveEntries(plan, entries);

        SkillPlan copy = service.copyPlan(plan, "Mining again");
        service.saveEntries(plan, List.of());
        service.renamePlan(copy, "Mining II");

        assertEquals(List.of(), service.entriesByPlan(PILOT).getOrDefault(plan.planId(), List.of()));
        assertEquals(entries, service.entriesByPlan(PILOT).get(copy.planId()));
        service.deletePlan(plan);
        assertEquals(List.of("Mining II"), service.plans(PILOT).stream().map(SkillPlan::name).toList());
    }

    @Test
    void theSkillQueueIsReadOnlyWithItsPermission() {
        when(skillsApi.getSkillQueue(PILOT, "token")).thenReturn(List.of(new SkillQueueDto(3300, 5, 0, null)));

        assertEquals(List.of(new SkillRequirement(3300, 5)), service.skillQueue(PILOT));
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.skillQueue(7));
        assertEquals("Add Sabina Preda again (File > Characters... > Add Character...) so Isolated Tech may read its "
                + "skill queue.", error.getMessage());
        verify(skillsApi, never()).getSkillQueue(eq(7L), any());
    }
}
