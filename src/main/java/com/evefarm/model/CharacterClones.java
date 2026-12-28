package com.evefarm.model;

import java.time.Instant;
import java.util.List;

public record CharacterClones(long characterId, Long homeLocationId, Instant lastCloneJump, Instant updated,
                              List<Clone> clones) {

    public static final long CURRENT = 0;

    public record Clone(long cloneId, Long locationId, String name, List<Integer> implants) {
    }

    public List<Integer> currentImplants() {
        return clones.stream().filter(clone -> clone.cloneId() == CURRENT).findFirst()
                .map(Clone::implants).orElse(List.of());
    }

    public List<Clone> jumpClones() {
        return clones.stream().filter(clone -> clone.cloneId() != CURRENT).toList();
    }
}
