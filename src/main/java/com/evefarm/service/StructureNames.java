package com.evefarm.service;

import com.evefarm.auth.AuthService;
import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.model.EveCharacter;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

public final class StructureNames {

    static final int MOST_QUESTIONS = 20;
    private static final Logger LOG = Logger.getLogger(StructureNames.class.getName());

    private final AuthService authService;
    private final CharacterService characterService;
    private final LocationNameCacheService locationNameCacheService;
    private final LocationCacheDao locationCacheDao;

    public StructureNames(AuthService authService, CharacterService characterService,
                          LocationNameCacheService locationNameCacheService, LocationCacheDao locationCacheDao) {
        this.authService = authService;
        this.characterService = characterService;
        this.locationNameCacheService = locationNameCacheService;
        this.locationCacheDao = locationCacheDao;
    }

    Map<Long, String> known(Collection<Long> structures) {
        return locationCacheDao.structureNames(structures);
    }

    boolean ask(Collection<Long> structures) {
        Optional<EveCharacter> main = characterService.listCharactersMainFirst().stream().findFirst();
        if (main.isEmpty()) {
            return false;
        }
        long characterId = main.get().characterId();
        Set<Long> answered = locationCacheDao.findExistingIds(structures, characterId);
        List<Long> questions = structures.stream().distinct().filter(structure -> !answered.contains(structure))
                .limit(MOST_QUESTIONS).toList();
        if (questions.isEmpty()) {
            return false;
        }
        try {
            locationNameCacheService.resolveLocations(questions, characterId,
                    authService.getValidAccessToken(characterId));
            return true;
        } catch (RuntimeException e) {
            LOG.warning("Couldn't ask for the names of " + questions.size() + " structures with "
                    + main.get().characterName() + ": " + e.getMessage());
            return false;
        }
    }
}
