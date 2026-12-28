package com.evefarm.model;

import com.evefarm.model.OrePlace.Space;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PlanetPlanSetup(
        StarMap.Kind placeKind,
        Long placeId,
        int jumpsAround,
        Integer productId,
        Double perDay,
        PlanetTier startFrom,
        int visitDays,
        double ownersTax,
        Map<Space, Double> perHead,
        Set<Long> leftOutCharacters,
        Set<Long> leftOutSystems,
        Set<Integer> bought,
        int extraCharacters,
        boolean startOver
) {

    public static final PlanetPlanSetup USUAL = new PlanetPlanSetup(null, null, 0, null, null, PlanetTier.RAW, 3,
            0.05, Map.of(), Set.of(), Set.of(), Set.of(), 0, false);

    public PlanetPlanSetup {
        startFrom = startFrom == null ? PlanetTier.RAW : startFrom;
        perHead = perHead == null ? Map.of() : Map.copyOf(perHead);
        leftOutCharacters = leftOutCharacters == null ? Set.of() : Set.copyOf(leftOutCharacters);
        leftOutSystems = leftOutSystems == null ? Set.of() : Set.copyOf(leftOutSystems);
        bought = bought == null ? Set.of() : Set.copyOf(bought);
    }

    public PlanetPlanSetup in(StarMap.Place place, int jumps) {
        return new PlanetPlanSetup(place.kind(), place.id(), jumps, productId, perDay, startFrom, visitDays,
                ownersTax, perHead, leftOutCharacters, leftOutSystems, bought, extraCharacters, startOver);
    }

    public PlanetPlanSetup making(Integer product, Double amountPerDay) {
        return new PlanetPlanSetup(placeKind, placeId, jumpsAround, product, amountPerDay, startFrom, visitDays,
                ownersTax, perHead, leftOutCharacters, leftOutSystems, bought, extraCharacters, startOver);
    }

    public PlanetPlanSetup worked(PlanetTier from, int daysBetweenVisits, double tax) {
        return new PlanetPlanSetup(placeKind, placeId, jumpsAround, productId, perDay, from, daysBetweenVisits,
                tax, perHead, leftOutCharacters, leftOutSystems, bought, extraCharacters, startOver);
    }

    public PlanetPlanSetup extracting(Space space, Double units) {
        Map<Space, Double> changed = new EnumMap<>(Space.class);
        changed.putAll(perHead);
        if (units == null) {
            changed.remove(space);
        } else {
            changed.put(space, units);
        }
        return new PlanetPlanSetup(placeKind, placeId, jumpsAround, productId, perDay, startFrom, visitDays,
                ownersTax, changed, leftOutCharacters, leftOutSystems, bought, extraCharacters, startOver);
    }

    public PlanetPlanSetup with(Set<Long> charactersLeftOut, int extra, boolean anew) {
        return new PlanetPlanSetup(placeKind, placeId, jumpsAround, productId, perDay, startFrom, visitDays,
                ownersTax, perHead, charactersLeftOut, leftOutSystems, bought, extra, anew);
    }

    public PlanetPlanSetup leavingOut(long systemId, boolean out) {
        return new PlanetPlanSetup(placeKind, placeId, jumpsAround, productId, perDay, startFrom, visitDays,
                ownersTax, perHead, leftOutCharacters, changed(leftOutSystems, systemId, out), bought,
                extraCharacters, startOver);
    }

    public PlanetPlanSetup buying(int typeId, boolean buys) {
        return new PlanetPlanSetup(placeKind, placeId, jumpsAround, productId, perDay, startFrom, visitDays,
                ownersTax, perHead, leftOutCharacters, leftOutSystems, changed(bought, typeId, buys),
                extraCharacters, startOver);
    }

    private static <T> Set<T> changed(Set<T> set, T item, boolean in) {
        Set<T> changed = new HashSet<>(set);
        if (in) {
            changed.add(item);
        } else {
            changed.remove(item);
        }
        return changed;
    }
}
