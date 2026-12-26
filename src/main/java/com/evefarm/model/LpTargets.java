package com.evefarm.model;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public record LpTargets(double byDefault, Map<Long, Double> own) {

    public record Worth(double isk, Double iskPerLp) {

        public boolean hasTarget() {
            return iskPerLp == null || iskPerLp > 0;
        }
    }

    public LpTargets {
        byDefault = Math.max(0, byDefault);
        own = Map.copyOf(own);
    }

    public double of(long corporationId) {
        return own.getOrDefault(corporationId, byDefault);
    }

    public Worth worth(Map<Long, Long> pointsByCorporation) {
        double isk = 0;
        Set<Double> used = new HashSet<>();
        for (Map.Entry<Long, Long> lp : pointsByCorporation.entrySet()) {
            double target = of(lp.getKey());
            isk += lp.getValue() * target;
            used.add(target);
        }
        if (used.isEmpty()) {
            used.addAll(own.values());
            used.add(byDefault);
        }
        return new Worth(isk, used.size() == 1 ? used.iterator().next() : null);
    }
}
