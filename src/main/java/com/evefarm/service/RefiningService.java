package com.evefarm.service;

import com.evefarm.db.dao.CharacterCloneDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.Refinery.Implant;
import com.evefarm.model.RefiningSetup;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

public final class RefiningService {

    private static final Logger LOG = Logger.getLogger(RefiningService.class.getName());
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Map<Integer, Implant> IMPLANTS =
            Map.of(27175, Implant.RX_801, 27169, Implant.RX_802, 27174, Implant.RX_804);

    private final SettingsDao settingsDao;
    private final CharacterService characterService;
    private final CharacterSkillDao characterSkillDao;
    private final CharacterCloneDao characterCloneDao;

    public record Refiner(Long characterId, String name, int reprocessing, int efficiency, Implant implant,
                          Refining refining) {
    }

    public RefiningService(SettingsDao settingsDao, CharacterService characterService,
                           CharacterSkillDao characterSkillDao, CharacterCloneDao characterCloneDao) {
        this.settingsDao = settingsDao;
        this.characterService = characterService;
        this.characterSkillDao = characterSkillDao;
        this.characterCloneDao = characterCloneDao;
    }

    public RefiningSetup setup() {
        String json = settingsDao.getOrDefault(SettingsDao.REFINING_SETUP, "");
        if (!json.isBlank()) {
            try {
                return MAPPER.readValue(json, RefiningSetup.class);
            } catch (JsonProcessingException e) {
                LOG.log(Level.WARNING, "Couldn't read the saved refining setup", e);
            }
        }
        double yield = settingsDao.getDouble(SettingsDao.MINING_REFINE_RATE, RefiningSetup.BEST_YIELD * 100) / 100;
        return RefiningSetup.fixed(Math.clamp(yield, 0, 1), RefiningSetup.BEST_GAS_YIELD);
    }

    public void save(RefiningSetup setup) {
        try {
            settingsDao.set(SettingsDao.REFINING_SETUP, MAPPER.writeValueAsString(setup));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to save the refining setup", e);
        }
    }

    public Refining refining() {
        return refining(setup());
    }

    public Refining refining(RefiningSetup setup) {
        return new Refining(setup, levels(setup.characterId()));
    }

    private IntUnaryOperator levels(Long characterId) {
        if (characterId == null) {
            return Refining.ALL_AT_FIVE;
        }
        Map<Integer, Integer> levels = characterSkillDao.activeLevels().getOrDefault(characterId, Map.of());
        return skillId -> levels.getOrDefault(skillId, 0);
    }

    public Implant implant(long characterId) {
        Stream<Integer> current = characterSkillDao.find(characterId).map(CharacterSkills::implants)
                .map(Collection::stream).orElseGet(Stream::empty);
        Stream<Integer> inClones = characterCloneDao.find(characterId)
                .map(clones -> clones.clones().stream().flatMap(clone -> clone.implants().stream()))
                .orElseGet(Stream::empty);
        return Stream.concat(current, inClones)
                .map(typeId -> IMPLANTS.getOrDefault(typeId, Implant.NONE))
                .max(Comparator.naturalOrder()).orElse(Implant.NONE);
    }

    public List<Refiner> refiners(RefiningSetup setup) {
        Map<Long, Map<Integer, Integer>> levels = characterSkillDao.activeLevels();
        List<Refiner> refiners = new ArrayList<>();
        refiners.add(refiner(null, "All skills at V", Refining.ALL_AT_FIVE, Implant.RX_804, setup));
        for (EveCharacter character : characterService.listCharactersMainFirst()) {
            Map<Integer, Integer> own = levels.get(character.characterId());
            if (own != null) {
                refiners.add(refiner(character.characterId(), character.characterName(),
                        skillId -> own.getOrDefault(skillId, 0), implant(character.characterId()), setup));
            }
        }
        return refiners;
    }

    private static Refiner refiner(Long characterId, String name, IntUnaryOperator levels, Implant implant,
                                   RefiningSetup setup) {
        return new Refiner(characterId, name, levels.applyAsInt(Refining.REPROCESSING),
                levels.applyAsInt(Refining.REPROCESSING_EFFICIENCY), implant,
                new Refining(setup.withCharacter(characterId, implant), levels));
    }
}
