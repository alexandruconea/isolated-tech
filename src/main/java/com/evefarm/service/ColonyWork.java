package com.evefarm.service;

import com.evefarm.model.PlanetTier;

import java.util.List;
import java.util.Map;

public record ColonyWork(int typeId, List<Step> steps, Map<Integer, Double> extracted, Map<Integer, Double> brought,
                         double volumeBrought, double volumeMade) {

    public record Step(int typeId, PlanetTier tier, double factories) {
    }

    boolean needsHighTech() {
        return steps.stream().anyMatch(step -> step.tier() == PlanetTier.P4);
    }
}
