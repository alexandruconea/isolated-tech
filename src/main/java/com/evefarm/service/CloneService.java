package com.evefarm.service;

import com.evefarm.db.dao.CharacterCloneDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.esi.ClonesApi;
import com.evefarm.esi.EsiException;
import com.evefarm.esi.SkillCatalogApi;
import com.evefarm.esi.dto.CharacterClonesDto;
import com.evefarm.model.CharacterClones;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.OwnedSkill;
import com.evefarm.model.SkillInfo;
import com.evefarm.util.DateUtil;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public final class CloneService {

    static final String COOLDOWN_SKILL = "Infomorph Synchronizing";
    private static final int SLOT_ATTRIBUTE = 331;
    private static final Duration COOLDOWN = Duration.ofHours(24);
    private static final Logger LOG = Logger.getLogger(CloneService.class.getName());

    public record Implant(int typeId, String name, int slot, double price) {
    }

    public record CloneView(long cloneId, String location, String name, List<Implant> implants) {

        public double value() {
            return implants.stream().mapToDouble(Implant::price).sum();
        }
    }

    public record Overview(long characterId, String characterName, String home, Instant lastCloneJump,
                           Instant readyAt, Instant updated, CloneView current, List<CloneView> jumpClones) {
    }

    private final ClonesApi clonesApi;
    private final CharacterCloneDao cloneDao;
    private final CharacterSkillDao skillDao;
    private final SkillCatalogService skillCatalogService;
    private final SkillCatalogApi skillCatalogApi;
    private final LocationNameCacheService locationNames;
    private final LocationCacheDao locationCacheDao;
    private final TypeNameCacheService typeNames;
    private final PriceService priceService;

    public CloneService(ClonesApi clonesApi, CharacterCloneDao cloneDao, CharacterSkillDao skillDao,
                        SkillCatalogService skillCatalogService, SkillCatalogApi skillCatalogApi,
                        LocationNameCacheService locationNames, LocationCacheDao locationCacheDao,
                        TypeNameCacheService typeNames, PriceService priceService) {
        this.clonesApi = clonesApi;
        this.cloneDao = cloneDao;
        this.skillDao = skillDao;
        this.skillCatalogService = skillCatalogService;
        this.skillCatalogApi = skillCatalogApi;
        this.locationNames = locationNames;
        this.locationCacheDao = locationCacheDao;
        this.typeNames = typeNames;
        this.priceService = priceService;
    }

    public void refresh(long characterId, String accessToken, List<Integer> activeImplants) {
        CharacterClonesDto dto = clonesApi.getClones(characterId, accessToken);
        List<CharacterClones.Clone> clones = new ArrayList<>();
        clones.add(new CharacterClones.Clone(CharacterClones.CURRENT, null, null, orEmpty(activeImplants)));
        for (CharacterClonesDto.JumpClone jump : orEmpty(dto.jumpClones())) {
            clones.add(new CharacterClones.Clone(jump.jumpCloneId(), jump.locationId(), jump.name(),
                    orEmpty(jump.implants())));
        }
        Long home = dto.homeLocation() == null ? null : dto.homeLocation().locationId();
        cloneDao.save(new CharacterClones(characterId, home,
                DateUtil.parseInstant(dto.lastCloneJumpDate()).orElse(null), Instant.now(), clones));

        Set<Long> places = clones.stream().map(CharacterClones.Clone::locationId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        places.add(home);
        places.remove(null);
        if (!places.isEmpty()) {
            locationNames.resolveLocations(places, characterId, accessToken);
        }
        List<Integer> implantIds = clones.stream().flatMap(clone -> clone.implants().stream()).distinct().toList();
        if (!implantIds.isEmpty()) {
            typeNames.resolveTypes(implantIds);
            implantIds.forEach(this::findSlot);
        }
    }

    public List<Overview> overviews(List<EveCharacter> characters) {
        return characters.stream()
                .flatMap(character -> cloneDao.find(character.characterId()).stream()
                        .map(clones -> overview(character, clones)))
                .toList();
    }

    private Overview overview(EveCharacter character, CharacterClones clones) {
        long characterId = character.characterId();
        Instant lastJump = clones.lastCloneJump();
        Instant readyAt = lastJump == null ? null : lastJump.plus(cooldown(characterId));
        CloneView current = view(new CharacterClones.Clone(CharacterClones.CURRENT, null, null,
                clones.currentImplants()), characterId);
        List<CloneView> jumpClones = clones.jumpClones().stream()
                .map(clone -> view(clone, characterId))
                .sorted(Comparator.comparing(CloneView::location, String.CASE_INSENSITIVE_ORDER)
                        .thenComparingLong(CloneView::cloneId))
                .toList();
        return new Overview(characterId, character.characterName(), place(clones.homeLocationId(), characterId),
                lastJump, readyAt, clones.updated(), current, jumpClones);
    }

    private CloneView view(CharacterClones.Clone clone, long characterId) {
        List<Implant> implants = clone.implants().stream()
                .map(typeId -> new Implant(typeId, typeNames.resolveType(typeId).name(),
                        cloneDao.slot(typeId).orElse(0), priceService.getUnitPrice(typeId).orElse(0)))
                .sorted(Comparator.comparingInt((Implant implant) -> implant.slot() == 0
                                ? Integer.MAX_VALUE : implant.slot())
                        .thenComparing(Implant::name))
                .toList();
        String name = clone.name() == null || clone.name().isBlank() ? "" : clone.name().strip();
        return new CloneView(clone.cloneId(), place(clone.locationId(), characterId), name, implants);
    }

    private String place(Long locationId, long characterId) {
        if (locationId == null) {
            return "";
        }
        return locationCacheDao.findName(locationId, characterId).orElse("Location #" + locationId);
    }

    private Duration cooldown(long characterId) {
        int level = skillDao.find(characterId).stream()
                .flatMap(skills -> skills.skills().stream())
                .filter(skill -> shortensCooldown(skill.skillId()))
                .mapToInt(OwnedSkill::activeLevel)
                .max()
                .orElse(0);
        return COOLDOWN.minusHours(level);
    }

    private boolean shortensCooldown(int skillId) {
        SkillInfo skill = skillCatalogService.catalog().get(skillId);
        return skill != null && COOLDOWN_SKILL.equals(skill.name());
    }

    private void findSlot(int typeId) {
        if (cloneDao.slot(typeId).isPresent()) {
            return;
        }
        try {
            Double slot = skillCatalogApi.getType(typeId).attributes().get(SLOT_ATTRIBUTE);
            if (slot != null) {
                cloneDao.saveSlot(typeId, (int) Math.round(slot));
            }
        } catch (EsiException e) {
            LOG.log(Level.WARNING, "Couldn't read the slot of implant " + typeId, e);
        }
    }

    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }
}
