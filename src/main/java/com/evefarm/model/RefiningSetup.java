package com.evefarm.model;

import com.evefarm.model.Refinery.Implant;
import com.evefarm.model.Refinery.Location;
import com.evefarm.model.Refinery.Rig;

public record RefiningSetup(
        boolean workedOut,
        double fixedYield,
        double fixedGasYield,
        Long characterId,
        Implant implant,
        Refinery refinery,
        Location location,
        Rig oreRig,
        Rig iceRig,
        Rig moonRig,
        double tax
) {

    public static final double BEST_YIELD = 0.906;
    public static final double BEST_GAS_YIELD = 0.95;

    public static RefiningSetup fixed(double yield, double gasYield) {
        return new RefiningSetup(false, yield, gasYield, null, Implant.NONE, Refinery.TATARA, Location.NULL,
                Rig.T2, Rig.T2, Rig.T2, 0);
    }

    public Rig rig(OreKind kind) {
        if (!refinery.isStructure()) {
            return Rig.NONE;
        }
        return switch (kind) {
            case ORE -> oreRig;
            case ICE -> iceRig;
            case MOON -> moonRig;
            case GAS -> Rig.NONE;
        };
    }

    public RefiningSetup withCharacter(Long characterId, Implant implant) {
        return new RefiningSetup(true, fixedYield, fixedGasYield, characterId, implant, refinery, location, oreRig,
                iceRig, moonRig, tax);
    }
}
