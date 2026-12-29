package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetSchematic;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public final class PlanetTemplateWork {

    private static final double SECONDS_PER_HOUR = 3_600;
    private static final double NOTHING = 1e-6;
    static final int MOST_BETWEEN = 5;

    public record Flow(Map<Integer, Double> takenAway, Map<Integer, Double> brought, double hours) {

        double share(double hoursBetweenVisits) {
            return Math.min(1, hours / hoursBetweenVisits);
        }
    }

    public enum Flaw { NO_INPUT, OUTPUT_LOST, NO_RECIPE, NO_RESOURCE, NO_LINK, TOO_FAR, UNKNOWN_BUILDING }

    public record Problem(Flaw flaw, int count, int productId, int inputId) {
    }

    private final PlanetTemplate template;
    private final PlanetChains chains;
    private final List<PlanetBuilding> kinds;
    private final Map<PlanetBuilding, Integer> counts = new EnumMap<>(PlanetBuilding.class);
    private final Map<Integer, Integer> factories = new TreeMap<>();
    private final Map<Integer, Integer> heads = new TreeMap<>();

    PlanetTemplateWork(PlanetTemplate template, PlanetChains chains) {
        this.template = template;
        this.chains = chains;
        kinds = template.buildings().stream().map(building -> chains.item(building.typeId()).building()
                .orElse(null)).toList();
        for (int i = 0; i < kinds.size(); i++) {
            Building building = template.buildings().get(i);
            PlanetBuilding kind = kinds.get(i);
            if (kind != null) {
                counts.merge(kind, 1, Integer::sum);
            }
            if (kind == PlanetBuilding.EXTRACTOR && building.productId() != null) {
                heads.merge(building.productId(), building.heads(), Integer::sum);
            } else if (isWorkingFactory(i)) {
                factories.merge(building.productId(), 1, Integer::sum);
            }
        }
    }

    static boolean isFactory(PlanetBuilding kind) {
        return kind == PlanetBuilding.BASIC_FACTORY || kind == PlanetBuilding.ADVANCED_FACTORY
                || kind == PlanetBuilding.HIGH_TECH_FACTORY;
    }

    boolean isWorkingFactory(int building) {
        Integer product = template.buildings().get(building).productId();
        return isFactory(kinds.get(building)) && product != null && chains.recipe(product) != null
                && chains.tier(product).madeIn() == kinds.get(building);
    }

    public PlanetTemplate template() {
        return template;
    }

    public PlanetBuilding kind(int building) {
        return kinds.get(building);
    }

    public Map<PlanetBuilding, Integer> counts() {
        return counts;
    }

    public Map<Integer, Integer> factories() {
        return factories;
    }

    public Map<Integer, Integer> heads() {
        return heads;
    }

    public boolean extracts() {
        return counts.containsKey(PlanetBuilding.EXTRACTOR);
    }

    public boolean suits(PlanetType type) {
        return type.resources().containsAll(heads.keySet())
                && (type.hostsHighTech() || !counts.containsKey(PlanetBuilding.HIGH_TECH_FACTORY));
    }

    public double cpu(int radiusKm, int withHeads) {
        return counts.entrySet().stream().mapToDouble(entry -> entry.getValue() * entry.getKey().cpu()).sum()
                + withHeads * PlanetBuilding.EXTRACTOR_HEAD.cpu()
                + linksCpu(radiusKm);
    }

    public double power(int radiusKm, int withHeads) {
        return counts.entrySet().stream().mapToDouble(entry -> entry.getValue() * entry.getKey().power()).sum()
                + withHeads * PlanetBuilding.EXTRACTOR_HEAD.power()
                + linksPower(radiusKm);
    }

    double linksCpu(int radiusKm) {
        return template.links().stream().mapToDouble(link -> LinkLoad.cpu(km(link, radiusKm), link.level())).sum();
    }

    double linksPower(int radiusKm) {
        return template.links().stream().mapToDouble(link -> LinkLoad.power(km(link, radiusKm), link.level())).sum();
    }

    double km(Link link, int radiusKm) {
        return template.angle(link) * radiusKm;
    }

    // the most heads there is room for, or -1 when even one for each extractor is too much
    public int headsThatFit(CommandCenter commandCenter, int radiusKm) {
        int least = extracts() ? Math.min(counts.get(PlanetBuilding.EXTRACTOR), template.heads()) : template.heads();
        for (int fewer = template.heads(); fewer >= least; fewer--) {
            if (cpu(radiusKm, fewer) <= commandCenter.cpu() && power(radiusKm, fewer) <= commandCenter.power()) {
                return fewer;
            }
        }
        return -1;
    }

    double cost(CommandCenter commandCenter) {
        return commandCenter.cost() + counts.entrySet().stream()
                .mapToDouble(entry -> entry.getValue() * entry.getKey().cost()).sum();
    }

    // everything an hour, when the extractors bring all that the factories can take
    public Flow most() {
        return flow(Double.POSITIVE_INFINITY, template.heads(), heads.keySet());
    }

    // the extractors bring only what is there
    Flow flow(double perHead, int withHeads, Collection<Integer> there) {
        double share = template.heads() == 0 ? 0 : withHeads / (double) template.heads();
        Map<Integer, Double> supply = new LinkedHashMap<>();
        heads.forEach((raw, count) -> supply.put(raw, count == 0 || !there.contains(raw) ? 0
                : count * share * perHead));
        Map<Integer, Double> wanted = wanted();
        Map<Integer, Double> used = new TreeMap<>();
        for (PlanetTier tier : PlanetTier.values()) {
            factories.forEach((product, count) -> {
                if (chains.tier(product) == tier) {
                    PlanetSchematic recipe = chains.recipe(product);
                    double supplied = recipe.inputs().keySet().stream().filter(this::isMadeHere)
                            .mapToDouble(input -> Math.min(1, supply.getOrDefault(input, 0.0) / wanted.get(input)))
                            .min().orElse(1);
                    double cycles = cyclesPerHour(product) * count * supplied;
                    supply.put(product, cycles * recipe.outputQuantity());
                    recipe.inputs().forEach((input, units) -> used.merge(input, cycles * units, Double::sum));
                }
            });
        }
        Map<Integer, Double> brought = new LinkedHashMap<>();
        used.forEach((input, units) -> {
            if (!isMadeHere(input) && units > NOTHING) {
                brought.put(input, units);
            }
        });
        Map<Integer, Double> takenAway = new LinkedHashMap<>();
        supply.forEach((item, units) -> {
            double left = units - used.getOrDefault(item, 0.0);
            boolean isKept = factories.containsKey(item) || !used.containsKey(item);
            if (isKept && left > NOTHING && Double.isFinite(left)) {
                takenAway.put(item, left);
            }
        });
        return new Flow(takenAway, brought, hours(takenAway, brought));
    }

    // what the factories take an hour when all of them work
    Map<Integer, Double> wanted() {
        Map<Integer, Double> wanted = new TreeMap<>();
        factories.forEach((product, count) -> chains.recipe(product).inputs().forEach((input, units) ->
                wanted.merge(input, cyclesPerHour(product) * count * units, Double::sum)));
        return wanted;
    }

    private boolean isMadeHere(int item) {
        return heads.containsKey(item) || factories.containsKey(item);
    }

    private double cyclesPerHour(int product) {
        return SECONDS_PER_HOUR / chains.recipe(product).cycleSeconds();
    }

    double cyclesOf(int factory) {
        return cyclesPerHour(template.buildings().get(factory).productId());
    }

    // until the first of its stores is empty or full
    private double hours(Map<Integer, Double> takenAway, Map<Integer, Double> brought) {
        if (volume(takenAway) + volume(brought) <= 0) {
            return Double.POSITIVE_INFINITY;
        }
        Map<Integer, Double> emptied = perStore(brought, Route::from, Route::to);
        Map<Integer, Double> filled = perStore(takenAway, Route::to, Route::from);
        Set<Integer> stores = new TreeSet<>(emptied.keySet());
        stores.addAll(filled.keySet());
        return stores.stream().mapToDouble(store -> capacity(store)
                / Math.max(emptied.getOrDefault(store, 0.0), filled.getOrDefault(store, 0.0))).min().orElse(0);
    }

    private Map<Integer, Double> perStore(Map<Integer, Double> units, ToIntFunction<Route> store,
                                          ToIntFunction<Route> worker) {
        List<Route> stored = template.routes().stream().filter(route -> units.containsKey(route.typeId())
                && capacity(store.applyAsInt(route)) > 0).toList();
        Map<Integer, Double> all = new TreeMap<>();
        stored.forEach(route -> all.merge(route.typeId(), perHour(route, worker), Double::sum));
        Map<Integer, Double> volumes = new TreeMap<>();
        stored.forEach(route -> volumes.merge(store.applyAsInt(route), perHour(route, worker)
                / all.get(route.typeId()) * units.get(route.typeId()) * volume(route.typeId()),
                Double::sum));
        return volumes;
    }

    private double perHour(Route route, ToIntFunction<Route> worker) {
        int building = worker.applyAsInt(route);
        return Math.max(1, route.quantity()) * (isWorkingFactory(building) ? cyclesOf(building) : 1);
    }

    private double capacity(int building) {
        return kinds.get(building) == null ? 0 : kinds.get(building).capacity();
    }

    double volume(int item) {
        return chains.item(item).volume();
    }

    private double volume(Map<Integer, Double> units) {
        return units.entrySet().stream().mapToDouble(entry -> entry.getValue() * volume(entry.getKey())).sum();
    }

    public List<Problem> problems() {
        Map<Integer, Map<Integer, Integer>> withoutInput = new TreeMap<>();
        Map<Integer, Integer> withoutOutput = new TreeMap<>();
        int withoutRecipe = 0;
        for (int i = 0; i < kinds.size(); i++) {
            if (!isFactory(kinds.get(i))) {
                continue;
            }
            if (!isWorkingFactory(i)) {
                withoutRecipe++;
                continue;
            }
            int factory = i;
            int product = template.buildings().get(i).productId();
            missing(factory).forEach(input -> withoutInput.computeIfAbsent(product, ignored -> new TreeMap<>())
                    .merge(input, 1, Integer::sum));
            if (isLosingOutput(factory)) {
                withoutOutput.merge(product, 1, Integer::sum);
            }
        }
        List<Problem> problems = new ArrayList<>();
        withoutInput.forEach((product, inputs) -> inputs.forEach((input, count) ->
                problems.add(new Problem(Flaw.NO_INPUT, count, product, input))));
        withoutOutput.forEach((product, count) -> problems.add(new Problem(Flaw.OUTPUT_LOST, count, product, 0)));
        add(problems, Flaw.NO_RECIPE, withoutRecipe);
        add(problems, Flaw.NO_RESOURCE, (int) IntStream.range(0, kinds.size()).filter(this::isIdleExtractor).count());
        add(problems, Flaw.TOO_FAR, (int) template.routes().stream()
                .filter(route -> route.path().size() - 2 > MOST_BETWEEN).count());
        add(problems, Flaw.NO_LINK, (int) template.routes().stream().filter(route -> !isLinked(route)).count());
        add(problems, Flaw.UNKNOWN_BUILDING, (int) IntStream.range(0, kinds.size()).filter(this::isUnknown).count());
        return problems;
    }

    // the extractors and factories the problems are about
    public Set<Integer> notWorking() {
        return IntStream.range(0, kinds.size()).filter(i -> isIdleExtractor(i) || isFactory(kinds.get(i))
                && (!isWorkingFactory(i) || !missing(i).isEmpty() || isLosingOutput(i))).boxed()
                .collect(Collectors.toSet());
    }

    private boolean isIdleExtractor(int building) {
        return kinds.get(building) == PlanetBuilding.EXTRACTOR
                && template.buildings().get(building).productId() == null;
    }

    private List<Integer> missing(int factory) {
        return chains.recipe(template.buildings().get(factory).productId()).inputs().entrySet().stream()
                .filter(input -> arriving(factory, input.getKey()) < input.getValue()).map(Map.Entry::getKey).toList();
    }

    private boolean isLosingOutput(int factory) {
        int product = template.buildings().get(factory).productId();
        return template.routes().stream().noneMatch(route -> route.from() == factory && route.typeId() == product);
    }

    private boolean isUnknown(int building) {
        return kinds.get(building) == null && chains.item(template.buildings().get(building).typeId()).groupId()
                != PlanetItem.COMMAND_CENTER_GROUP;
    }

    private static void add(Collection<Problem> problems, Flaw flaw, int count) {
        if (count > 0) {
            problems.add(new Problem(flaw, count, 0, 0));
        }
    }

    private long arriving(int factory, int input) {
        return template.routes().stream().filter(route -> route.to() == factory && route.typeId() == input)
                .mapToLong(Route::quantity).sum();
    }

    private boolean isLinked(Route route) {
        return IntStream.range(1, route.path().size()).allMatch(step -> template.links().stream()
                .anyMatch(link -> link.joins(route.path().get(step - 1), route.path().get(step))));
    }
}
