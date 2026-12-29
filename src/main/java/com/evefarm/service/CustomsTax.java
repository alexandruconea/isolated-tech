package com.evefarm.service;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.PlanetSystem;
import com.evefarm.service.PlanetPlan.Colonist;

import java.util.Map;

record CustomsTax(PlanetChains chains, double ownersTax) {

    private static final double NPC_TAX = 0.10;
    private static final double NPC_TAX_OFF_PER_LEVEL = 0.1;
    private static final double IMPORT_SHARE = 0.5;

    double on(Colonist colonist, PlanetSystem system, Map<Integer, Double> takenAway, Map<Integer, Double> brought) {
        double share = ownersTax + (system.space() == Space.HIGH
                ? NPC_TAX * (1 - NPC_TAX_OFF_PER_LEVEL * colonist.customsCode()) : 0);
        return share * (value(takenAway) + IMPORT_SHARE * value(brought));
    }

    private double value(Map<Integer, Double> units) {
        return units.entrySet().stream()
                .mapToDouble(item -> item.getValue() * chains.tier(item.getKey()).customsValue()).sum();
    }
}
