package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetSchematic;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ColonyDesign.Site;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.util.RomanNumerals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.evefarm.model.PlanetBuilding.EXTRACTOR;
import static com.evefarm.model.PlanetBuilding.EXTRACTOR_HEAD;
import static com.evefarm.model.PlanetBuilding.LAUNCHPAD;
import static com.evefarm.model.PlanetBuilding.STORAGE;

// the templates Isolated Tech makes itself: P1 from the ground, everything else from what is brought
final class PlanetTemplateMaker {

    static final int USUAL_RADIUS = 10_000;
    private static final int MOST_STORAGES = 10;
    // a little is left free, in case EVE rounds the links another way
    private static final double ROOM = 0.995;
    private static final double SECONDS_PER_HOUR = 3_600;
    private static final double ROUNDING = 1e-6;

    private record Plan(PlanetBuilding factory, int factories, int heads, int launchpads, int storages,
                        double perHour) {

        // the most first, then without what has to be carried on from the launchpad, then the cheaper
        private static final Comparator<Plan> BEST_FIRST = Comparator.comparingDouble(Plan::perHour).reversed()
                .thenComparingInt(Plan::storages).thenComparingInt(Plan::launchpads).thenComparingInt(Plan::heads)
                .thenComparingInt(Plan::factories);

        private int extractors() {
            return Math.ceilDiv(heads, ColonyDesign.HEADS_PER_EXTRACTOR);
        }

        // what is extracted waits in a storage of its own, so it never takes the room of what is made
        private int rawStorages() {
            return heads > 0 ? 1 : 0;
        }

        private int links() {
            return factories + extractors() + launchpads + storages + rawStorages() - 1;
        }

        private boolean fits(Site site) {
            double km = PlanetTemplateLayout.GAP * site.radiusKm();
            CommandCenter commandCenter = site.commandCenter();
            return factories * factory.cpu() + extractors() * EXTRACTOR.cpu() + heads * EXTRACTOR_HEAD.cpu()
                    + launchpads * LAUNCHPAD.cpu() + (storages + rawStorages()) * STORAGE.cpu()
                    + links() * LinkLoad.cpu(km, 0) <= commandCenter.cpu() * ROOM
                    && factories * factory.power() + extractors() * EXTRACTOR.power()
                    + heads * EXTRACTOR_HEAD.power() + launchpads * LAUNCHPAD.power()
                    + (storages + rawStorages()) * STORAGE.power() + links() * LinkLoad.power(km, 0)
                    <= commandCenter.power() * ROOM;
        }
    }

    private record Made(int typeId, PlanetType planet, int level, Plan plan) {
    }

    private final PlanetChains chains;
    private final Map<PlanetType, Map<PlanetBuilding, Integer>> buildings = new EnumMap<>(PlanetType.class);
    private final Map<Made, PlanetTemplateWork> made = new ConcurrentHashMap<>();

    PlanetTemplateMaker(PlanetChains chains) {
        this.chains = chains;
        for (PlanetType type : PlanetType.values()) {
            buildings.put(type, chains.buildings(type));
        }
    }

    List<PlanetItem> products() {
        return Arrays.stream(PlanetTier.values()).filter(tier -> tier != PlanetTier.RAW)
                .flatMap(tier -> chains.items(tier).stream())
                .filter(item -> chains.recipe(item.typeId()) != null && usualPlanet(item.typeId()) != null).toList();
    }

    // most of the planets are smaller, so it fits on them too
    Planet usualPlanet(int typeId) {
        return Stream.of(PlanetType.values()).filter(type -> isMadeOn(typeId, type)).findFirst()
                .map(type -> new Planet(0, 0, type, USUAL_RADIUS)).orElse(null);
    }

    boolean isMadeOn(int typeId, PlanetType type) {
        return type.resources().containsAll(raws(typeId)) && buildings.get(type).keySet()
                .containsAll(List.of(LAUNCHPAD, STORAGE, EXTRACTOR, chains.tier(typeId).madeIn()));
    }

    private List<Integer> raws(int typeId) {
        return chains.recipe(typeId).inputs().keySet().stream()
                .filter(input -> chains.tier(input) == PlanetTier.RAW).toList();
    }

    PlanetTemplateWork make(int typeId, PlanetType planet, Site site) {
        Plan plan = raws(typeId).isEmpty() ? brought(typeId, site) : extracted(typeId, site);
        return made.computeIfAbsent(new Made(typeId, planet, site.commandCenter().level(), plan),
                key -> new PlanetTemplateWork(template(key), chains));
    }

    private Plan brought(int typeId, Site site) {
        PlanetBuilding factory = chains.tier(typeId).madeIn();
        PlanetSchematic recipe = chains.recipe(typeId);
        double volume = Math.max(volume(recipe.inputs()), recipe.outputQuantity() * chains.item(typeId).volume())
                * cyclesPerHour(recipe) * site.hoursBetweenVisits();
        int byLaunchpad = (int) (LAUNCHPAD.capacity() / volume + ROUNDING);
        int byStorage = (int) (STORAGE.capacity() / volume + ROUNDING);
        Plan best = null;
        for (int launchpads = 1; launchpads <= ColonyDesign.MOST_LAUNCHPADS; launchpads++) {
            for (int storages = 0; storages <= MOST_STORAGES; storages++) {
                // when even a storage is too small for one factory, each store gets one all the same
                int factories = Math.min(site.commandCenter().cpu() / factory.cpu(), byStorage == 0
                        ? launchpads + storages : launchpads * byLaunchpad + storages * byStorage);
                Plan plan = new Plan(factory, factories, 0, launchpads, storages, factories);
                while (plan.factories() > 0 && !plan.fits(site)) {
                    plan = new Plan(factory, plan.factories() - 1, 0, launchpads, storages, plan.factories() - 1);
                }
                best = better(best, plan);
            }
        }
        return best == null ? new Plan(factory, 1, 0, 1, 0, 1) : best;
    }

    private static Plan better(Plan one, Plan other) {
        return other.factories() == 0 || one != null && Plan.BEST_FIRST.compare(one, other) <= 0 ? one : other;
    }

    private Plan extracted(int typeId, Site site) {
        PlanetBuilding factory = chains.tier(typeId).madeIn();
        PlanetSchematic recipe = chains.recipe(typeId);
        double taken = recipe.inputs().values().iterator().next() * cyclesPerHour(recipe);
        double volume = recipe.outputQuantity() * cyclesPerHour(recipe) * chains.item(typeId).volume()
                * site.hoursBetweenVisits();
        Plan best = null;
        int power = site.commandCenter().power();
        for (int heads = 1; heads <= power / EXTRACTOR_HEAD.power(); heads++) {
            double enoughFor = heads * site.perHead() / taken;
            int mostFactories = (int) Math.min(power / factory.power(), Math.ceil(enoughFor));
            for (int factories = 1; factories <= mostFactories; factories++) {
                double working = Math.min(factories, enoughFor);
                double each = working / factories * volume;
                for (int launchpads = 1; launchpads <= ColonyDesign.MOST_LAUNCHPADS; launchpads++) {
                    int more = factories - launchpads * (int) (LAUNCHPAD.capacity() / each + ROUNDING);
                    int storages = more <= 0 ? 0
                            : Math.ceilDiv(more, Math.max(1, (int) (STORAGE.capacity() / each + ROUNDING)));
                    Plan plan = new Plan(factory, factories, heads, launchpads, storages, working);
                    best = storages <= MOST_STORAGES && plan.fits(site) ? better(best, plan) : best;
                }
            }
        }
        return best == null ? new Plan(factory, 1, 1, 1, 0, 1) : best;
    }

    private double volume(Map<Integer, Integer> units) {
        return units.entrySet().stream().mapToDouble(item -> item.getValue() * chains.item(item.getKey()).volume())
                .sum();
    }

    private static double cyclesPerHour(PlanetSchematic recipe) {
        return SECONDS_PER_HOUR / recipe.cycleSeconds();
    }

    private PlanetTemplate template(Made key) {
        Plan plan = key.plan();
        Map<PlanetBuilding, Integer> types = buildings.get(key.planet());
        PlanetSchematic recipe = chains.recipe(key.typeId());
        List<PlanetBuilding> stores = new ArrayList<>(Collections.nCopies(plan.rawStorages(), STORAGE));
        stores.addAll(Collections.nCopies(plan.launchpads(), LAUNCHPAD));
        stores.addAll(Collections.nCopies(plan.storages(), STORAGE));
        PlanetTemplateLayout layout = new PlanetTemplateLayout(stores.size());
        List<Building> placed = new ArrayList<>();
        stores.forEach(store -> placed.add(building(types.get(store), layout, placed.size(), 0, null)));
        List<Route> routes = new ArrayList<>();
        for (int i = 0; i < plan.extractors(); i++) {
            int raw = recipe.inputs().keySet().iterator().next();
            int heads = (plan.heads() + i) / plan.extractors();
            int extractor = layout.addBetween(0, 0);
            placed.add(building(types.get(EXTRACTOR), layout, extractor, heads, raw));
            // EVE leaves this one out until the extractor has a program
            routes.add(new Route(layout.path(extractor, 0), raw, (long) heads * PlanetTemplateRouting.UNITS_PER_HEAD));
        }
        int[] served = new int[stores.size()];
        for (int i = 0; i < plan.factories(); i++) {
            int store = IntStream.range(plan.rawStorages(), stores.size()).boxed().min(Comparator.comparingDouble(
                    candidate -> (served[candidate] + 1) / stores.get(candidate).capacity())).orElseThrow();
            served[store]++;
            int source = plan.heads() > 0 ? 0 : store;
            int factory = layout.addBetween(source, store);
            placed.add(building(types.get(plan.factory()), layout, factory, 0, key.typeId()));
            recipe.inputs().forEach((input, units) ->
                    routes.add(new Route(layout.path(source, factory), input, units)));
            routes.add(new Route(layout.path(factory, store), key.typeId(), recipe.outputQuantity()));
        }
        String heads = plan.heads() == 0 ? "" : ", " + plan.heads() + " heads";
        return new PlanetTemplate(chains.name(key.typeId()) + " - Level " + RomanNumerals.of(key.level()) + heads,
                key.level(), List.copyOf(placed), layout.links(), List.copyOf(routes));
    }

    private static Building building(int typeId, PlanetTemplateLayout layout, int place, int heads, Integer product) {
        return new Building(typeId, PlanetTemplateGround.rounded(Math.PI / 2 + layout.up(place)),
                PlanetTemplateGround.rounded(Math.PI / 2 + layout.across(place)), heads, product);
    }

    static Stored file(PlanetTemplateWork work, Planet planet) {
        return PlanetTemplateFolder.stored(work.template(), planet);
    }
}
