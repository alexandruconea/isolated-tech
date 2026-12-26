package com.evefarm.service;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ColonyPacking.Found;
import com.evefarm.service.ColonyPacking.Need;
import com.evefarm.service.ColonyPacking.Spot;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlan.Colony;
import com.evefarm.service.PlanetPlan.Haul;
import com.evefarm.service.PlanetPlan.Money;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntPredicate;
import java.util.stream.Stream;

public final class PlanetPlanner {

    private static final double NPC_TAX = 0.10;
    private static final double NPC_TAX_OFF_PER_LEVEL = 0.1;
    private static final double IMPORT_SHARE = 0.5;
    private static final int MOST_EXTRA_COLONISTS = 50;
    private static final double AS_GOOD = 0.98;

    public record Area(List<PlanetSystem> systems, int[][] jumps) {

        Area without(Set<Long> systemIds) {
            return new Area(systems.stream().map(system -> systemIds.contains(system.id()) ? system.withoutPlanets()
                    : system).toList(), jumps);
        }
    }

    public record Terms(Map<Space, Double> perHead, int visitDays, double ownersTax, PlanetTier startFrom,
                        Set<Integer> bought) {
    }

    public record Market(Map<Integer, Double> prices, double fees) {
    }

    private record Cut(int typeId, ColonyWork factory, List<Need> extraction, Map<Integer, Double> bought,
                       Set<Integer> notHere) {

        boolean isPossible() {
            return factory == null || factory.extracted().isEmpty();
        }
    }

    private final PlanetChains chains;
    private final Area area;
    private final List<Colonist> colonists;
    private final Terms terms;
    private final Market market;
    private final List<Spot> spots = new ArrayList<>();
    private final Set<PlanetType> types = EnumSet.noneOf(PlanetType.class);

    public PlanetPlanner(PlanetChains chains, Area area, List<Colonist> colonists, Terms terms, Market market) {
        this.chains = chains;
        this.area = area;
        this.colonists = colonists.stream()
                .sorted(Comparator.comparing(Colonist::commandCenter).reversed()).toList();
        this.terms = terms;
        this.market = market;
        double share = PlanetSimulator.shareOfOneDayProgram(terms.visitDays());
        for (int i = 0; i < area.systems().size(); i++) {
            PlanetSystem system = area.systems().get(i);
            if (!system.closed()) {
                for (Planet planet : system.planets()) {
                    spots.add(new Spot(i, planet, terms.perHead().get(system.space()) * share));
                    types.add(planet.type());
                }
            }
        }
    }

    public PlanetPlan most(int typeId) {
        return best(typeId, null);
    }

    public PlanetPlan forAmount(int typeId, double perDay) {
        return best(typeId, perDay / PlanetPlan.HOURS_PER_DAY);
    }

    private PlanetPlan best(int typeId, Double perHour) {
        PlanetPlan carried = plan(cut(typeId, false), perHour);
        Cut onTheSpot = cut(typeId, true);
        if (onTheSpot.extraction().stream().noneMatch(need -> chains.tier(need.work().typeId()) == PlanetTier.P2)) {
            return carried;
        }
        PlanetPlan spot = plan(onTheSpot, perHour);
        return isBetter(carried, spot, perHour != null) ? carried : spot;
    }

    private static boolean isBetter(PlanetPlan carried, PlanetPlan spot, boolean wanted) {
        if (!carried.isPossible() || !spot.isPossible()) {
            return carried.isPossible();
        }
        if (wanted) {
            return carried.colonies().size() < spot.colonies().size();
        }
        Double profit = carried.money().profit();
        Double other = spot.money().profit();
        return profit == null || other == null ? carried.perHour() * AS_GOOD > spot.perHour()
                : profit - Math.abs(profit) * (1 - AS_GOOD) > other;
    }

    private Cut cut(int typeId, boolean onTheSpot) {
        IntPredicate wantsBought = item -> terms.bought().contains(item)
                || terms.startFrom() != PlanetTier.RAW && chains.tier(item).compareTo(terms.startFrom()) <= 0;
        IntPredicate extracted = item -> isExtractable(item, onTheSpot, wantsBought);
        if (extracted.test(typeId)) {
            return new Cut(typeId, null, List.of(new Need(chains.work(typeId, item -> false), 1)), Map.of(),
                    Set.of());
        }
        ColonyWork factory = chains.work(typeId, item -> item != typeId
                && (extracted.test(item) || wantsBought.test(item) || chains.tier(item) == PlanetTier.P1));
        List<Need> extraction = new ArrayList<>();
        Map<Integer, Double> bought = new LinkedHashMap<>();
        Set<Integer> notHere = new TreeSet<>(factory.extracted().keySet());
        factory.brought().forEach((item, units) -> {
            if (extracted.test(item)) {
                extraction.add(new Need(chains.work(item, ignored -> false), units));
                return;
            }
            bought.put(item, units);
            if (!wantsBought.test(item)) {
                notHere.addAll(chains.raws(item));
            }
        });
        return new Cut(typeId, factory, extraction, bought, notHere);
    }

    private boolean isExtractable(int item, boolean onTheSpot, IntPredicate wantsBought) {
        PlanetTier tier = chains.tier(item);
        return !wantsBought.test(item) && (tier == PlanetTier.P1 || onTheSpot && tier == PlanetTier.P2
                && chains.recipe(item).inputs().keySet().stream().noneMatch(wantsBought::test))
                && types.stream().anyMatch(type -> type.resources().containsAll(chains.raws(item)));
    }

    private PlanetPlan plan(Cut cut, Double perHour) {
        if (!cut.isPossible()) {
            return result(cut, Found.NOTHING, colonists);
        }
        if (perHour == null) {
            return result(cut, packing(cut, colonists).most(), colonists);
        }
        for (int extra = 0; extra <= MOST_EXTRA_COLONISTS; extra++) {
            List<Colonist> all = withExtra(extra);
            Found found = packing(cut, all).forRate(perHour);
            if (found != null) {
                return result(cut, found, all);
            }
        }
        return result(cut, Found.NOTHING, colonists);
    }

    private ColonyPacking packing(Cut cut, List<Colonist> all) {
        return new ColonyPacking(all, spots, area.jumps(), terms.visitDays() * PlanetPlan.HOURS_PER_DAY,
                cut.factory(), cut.extraction());
    }

    private List<Colonist> withExtra(int count) {
        return Stream.concat(colonists.stream(), Colonist.extra(count).stream()).toList();
    }

    private PlanetPlan result(Cut cut, Found found, List<Colonist> all) {
        ColonyPacking packing = packing(cut, all);
        List<Colony> colonies = found.colonies().stream().map(placed -> {
            Spot spot = spots.get(placed.spot());
            Colonist colonist = all.get(placed.colonist());
            return new Colony(colonist, area.systems().get(spot.system()), spot.planet(),
                    new ColonyDesign(packing.site(colonist.commandCenter(), placed.spot()), placed.jobs()));
        }).toList();
        double perHour = found.perHour();
        Map<Integer, Double> bought = new LinkedHashMap<>();
        cut.bought().forEach((item, units) -> bought.put(item, units * perHour));
        int extra = (int) found.colonies().stream().map(placed -> placed.colonist()).distinct()
                .filter(colonist -> all.get(colonist).isExtra()).count();
        return new PlanetPlan(cut.typeId(), perHour, colonies,
                chains.needs(cut.typeId(), perHour, cut.bought()::containsKey), bought, cut.notHere(), extra,
                money(cut.typeId(), perHour, colonies, bought), haul(found, colonies, bought));
    }

    private Haul haul(Found found, List<Colony> colonies, Map<Integer, Double> bought) {
        double volume = volume(bought)
                + colonies.stream().mapToDouble(colony -> volume(colony.design().takenAway())).sum();
        Set<Integer> stops = new TreeSet<>();
        found.colonies().forEach(placed -> stops.add(spots.get(placed.spot()).system()));
        return new Haul(volume * PlanetPlan.HOURS_PER_DAY, stops.size(), RoundTrip.jumps(area.jumps(), stops));
    }

    private double volume(Map<Integer, Double> units) {
        return units.entrySet().stream()
                .mapToDouble(item -> item.getValue() * chains.item(item.getKey()).volume()).sum();
    }

    private Money money(int typeId, double perHour, List<Colony> colonies, Map<Integer, Double> bought) {
        double day = PlanetPlan.HOURS_PER_DAY;
        Double price = market.prices().get(typeId);
        Double purchases = 0.0;
        for (Map.Entry<Integer, Double> item : bought.entrySet()) {
            Double asked = market.prices().get(item.getKey());
            purchases = asked == null || purchases == null ? null : purchases + item.getValue() * day * asked;
        }
        return new Money(price == null ? null : perHour * day * price * (1 - market.fees()), purchases,
                colonies.stream().mapToDouble(this::customs).sum() * day,
                colonies.stream().mapToDouble(colony -> colony.design().cost()).sum());
    }

    private double customs(Colony colony) {
        return customsTax(colony.colonist(), colony.system())
                * (customsValue(colony.design().takenAway()) + IMPORT_SHARE * customsValue(colony.design().brought()));
    }

    private double customsTax(Colonist colonist, PlanetSystem system) {
        return terms.ownersTax() + (system.space() == Space.HIGH
                ? NPC_TAX * (1 - NPC_TAX_OFF_PER_LEVEL * colonist.customsCode()) : 0);
    }

    private double customsValue(Map<Integer, Double> units) {
        return units.entrySet().stream()
                .mapToDouble(item -> item.getValue() * chains.tier(item.getKey()).customsValue()).sum();
    }
}
