package com.evefarm.service;

import com.evefarm.model.StarMap;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class JumpCounter {

    private static final Logger LOG = Logger.getLogger(JumpCounter.class.getName());

    private final Supplier<StarMap> stars;

    public JumpCounter(Supplier<StarMap> stars) {
        this.stars = stars;
    }

    public Map<Long, Integer> toSystem(Collection<Long> systems, long to) {
        if (systems.isEmpty()) {
            return Map.of();
        }
        StarMap map;
        try {
            map = stars.get();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "There's no star map, so nobody knows how many jumps the systems are away", e);
            return Map.of();
        }
        int target = map.indexOf(to);
        if (target < 0) {
            return Map.of();
        }
        int[] away = map.jumpsFrom(target, system -> map.system(system).id() != RoutePlanner.ZARZAKH);
        Map<Long, Integer> jumps = new HashMap<>();
        for (long system : systems) {
            int index = map.indexOf(system);
            if (index >= 0 && away[index] >= 0) {
                jumps.put(system, away[index]);
            }
        }
        return jumps;
    }
}
