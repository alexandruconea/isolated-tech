package com.evefarm.service;

import com.evefarm.db.dao.AcceleratorDao;
import com.evefarm.db.dao.ImplantBonusDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.SkillCatalogDao;
import com.evefarm.esi.SdeApi;
import com.evefarm.esi.UniverseApi;
import com.evefarm.model.Accelerator;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.SkillInfo;
import com.evefarm.model.SkillRequirement;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public final class SkillCatalogService {

    private static final Logger LOG = Logger.getLogger(SkillCatalogService.class.getName());
    private static final int SKILL_CATEGORY_ID = 16;
    private static final int BOOSTER_GROUP_ID = 303;
    private static final int BOOSTER_DURATION = 330;
    private static final String ACCELERATOR_NAME = "cerebral accelerator";
    private static final String EXPIRED_PREFIX = "expired";
    private static final int SKILL_RANK = 275;
    private static final int PRIMARY_ATTRIBUTE = 180;
    private static final int SECONDARY_ATTRIBUTE = 181;
    private static final int[][] REQUIRED_SKILLS = {
            {182, 277}, {183, 278}, {184, 279}, {1285, 1286}, {1289, 1287}, {1290, 1288}};
    private static final Map<Integer, String> ATTRIBUTE_NAMES = Map.of(
            164, CharacterAttributes.CHARISMA,
            165, CharacterAttributes.INTELLIGENCE,
            166, CharacterAttributes.MEMORY,
            167, CharacterAttributes.PERCEPTION,
            168, CharacterAttributes.WILLPOWER);

    private final SdeApi sde;
    private final UniverseApi universeApi;
    private final SkillCatalogDao skillCatalogDao;
    private final ImplantBonusDao implantBonusDao;
    private final AcceleratorDao acceleratorDao;
    private final CatalogRefresh skillsRefresh;
    private final CatalogRefresh acceleratorsRefresh;
    private volatile Map<Integer, SkillInfo> cached;

    public SkillCatalogService(SdeApi sde, UniverseApi universeApi, SkillCatalogDao skillCatalogDao,
                               ImplantBonusDao implantBonusDao, AcceleratorDao acceleratorDao,
                               SettingsDao settingsDao) {
        this.sde = sde;
        this.universeApi = universeApi;
        this.skillCatalogDao = skillCatalogDao;
        this.implantBonusDao = implantBonusDao;
        this.acceleratorDao = acceleratorDao;
        this.skillsRefresh = new CatalogRefresh(settingsDao, SettingsDao.SKILL_CATALOG_IMPORTED_AT,
                "the skill list");
        this.acceleratorsRefresh = new CatalogRefresh(settingsDao, SettingsDao.ACCELERATOR_CATALOG_IMPORTED_AT,
                "the cerebral accelerators");
    }

    public Map<Integer, SkillInfo> catalog() {
        Map<Integer, SkillInfo> skills = cached;
        if (skills == null) {
            skills = skillCatalogDao.loadAll();
            cached = skills;
        }
        return skills;
    }

    public void refreshIfStale() {
        skillsRefresh.ifDue(() -> !catalog().isEmpty(), this::importSkills);
    }

    private void importSkills() {
        List<SkillInfo> skills = download();
        if (skills.isEmpty()) {
            throw new IllegalStateException("EVE returned no skills");
        }
        skillCatalogDao.replaceAll(skills);
        cached = null;
        LOG.info("Imported " + skills.size() + " skills");
    }

    public List<Accelerator> accelerators() {
        acceleratorsRefresh.ifDue(() -> !acceleratorDao.catalog().isEmpty(), this::importAccelerators);
        return acceleratorDao.catalog();
    }

    private void importAccelerators() {
        Map<Integer, Map<Integer, Double>> candidates = sde.attributesOfTypesWith(BOOSTER_DURATION).entrySet().stream()
                .filter(type -> raisesEveryAttributeTheSame(bonusOf(type.getValue())))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        List<Accelerator> accelerators = PublishedItem.among(candidates, sde).stream()
                .filter(item -> item.group().groupId() == BOOSTER_GROUP_ID && isUsableAccelerator(item.name()))
                .flatMap(item -> toAccelerator(item).stream()).toList();
        acceleratorDao.replaceCatalog(accelerators);
        LOG.info("Imported " + accelerators.size() + " cerebral accelerators");
    }

    static boolean isUsableAccelerator(String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return lower.contains(ACCELERATOR_NAME) && !lower.startsWith(EXPIRED_PREFIX);
    }

    static boolean raisesEveryAttributeTheSame(CharacterAttributes bonus) {
        return bonus.charisma() > 0 && bonus.equals(CharacterAttributes.all(bonus.charisma()));
    }

    static Optional<Accelerator> toAccelerator(PublishedItem item) {
        double hours = item.attribute(BOOSTER_DURATION, 0) / 3_600_000;
        return hours <= 0 ? Optional.empty() : Optional.of(new Accelerator(item.typeId(), item.name(),
                bonusOf(item.attributes()).charisma(), hours));
    }

    private List<SkillInfo> download() {
        return PublishedItem.among(sde.attributesOfTypesWith(SKILL_RANK), sde).stream()
                .filter(item -> item.group().categoryId() == SKILL_CATEGORY_ID && item.group().published())
                .map(SkillCatalogService::toSkill)
                .toList();
    }

    static SkillInfo toSkill(PublishedItem item) {
        Map<Integer, Double> attributes = item.attributes();
        return new SkillInfo(item.typeId(), item.name(), item.group().name(), plainText(item.type().description()),
                Math.max(1, item.whole(SKILL_RANK, 1)), attributeName(attributes.get(PRIMARY_ATTRIBUTE)),
                attributeName(attributes.get(SECONDARY_ATTRIBUTE)), requirementsOf(attributes));
    }

    static List<SkillRequirement> requirementsOf(Map<Integer, Double> attributes) {
        List<SkillRequirement> requirements = new ArrayList<>();
        for (int[] pair : REQUIRED_SKILLS) {
            Double skill = attributes.get(pair[0]);
            if (skill != null && skill > 0) {
                int level = (int) Math.round(attributes.getOrDefault(pair[1], 1.0));
                requirements.add(new SkillRequirement((int) Math.round(skill),
                        Math.max(1, Math.min(SkillPlanner.MAX_LEVEL, level))));
            }
        }
        return requirements;
    }

    static CharacterAttributes bonusOf(Map<Integer, Double> attributes) {
        return new CharacterAttributes(bonus(attributes, 175), bonus(attributes, 176), bonus(attributes, 177),
                bonus(attributes, 178), bonus(attributes, 179));
    }

    private static int bonus(Map<Integer, Double> attributes, int attributeId) {
        return (int) Math.round(attributes.getOrDefault(attributeId, 0.0));
    }

    private static String attributeName(Double attributeId) {
        return attributeId == null ? null : ATTRIBUTE_NAMES.get((int) Math.round(attributeId));
    }

    static String plainText(String description) {
        if (description == null) {
            return "";
        }
        return description.replaceAll("<br\\s*/?>", "\n").replaceAll("<[^>]+>", "").strip();
    }

    public CharacterAttributes implantBonus(List<Integer> implantIds) {
        CharacterAttributes total = CharacterAttributes.NONE;
        for (int implantId : implantIds) {
            CharacterAttributes bonus = implantBonusDao.find(implantId).orElseGet(() -> {
                Map<Integer, Double> attributes = sde.attributes(implantId);
                CharacterAttributes fetched = bonusOf(attributes);
                if (!attributes.isEmpty()) {
                    implantBonusDao.save(implantId, fetched);
                }
                return fetched;
            });
            total = total.plus(bonus);
        }
        return total;
    }

    public record ItemRequirements(List<SkillRequirement> requirements, List<String> unknownNames) {
    }

    public ItemRequirements requirementsOfItems(List<String> names) {
        Map<String, Integer> ids = universeApi.resolveTypeIds(names);
        List<SkillRequirement> requirements = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        for (String name : names) {
            Integer typeId = ids.get(name.toLowerCase(Locale.ROOT));
            if (typeId == null) {
                unknown.add(name);
            } else {
                requirements.addAll(requirementsOf(sde.attributes(typeId)));
            }
        }
        return new ItemRequirements(requirements, unknown);
    }
}
