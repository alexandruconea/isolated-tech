package com.evefarm.service;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.model.PlanetTier;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

// makes a colony work again after a change: what is still right stays, what is missing is linked and routed anew
final class PlanetTemplateRouting {

    static final int UNITS_PER_HEAD = 3_000;
    private static final double AS_FAR = PlanetTemplateLayout.GAP / 4;
    private static final int NOWHERE = Integer.MAX_VALUE;

    private record Pair(int one, int other, boolean isLong, long far, int hops, double angle) {

        private static final Comparator<Pair> NEAREST = Comparator.comparing(Pair::isLong)
                .thenComparingLong(Pair::far).thenComparingInt(Pair::hops).thenComparingDouble(Pair::angle);
    }

    private final PlanetChains chains;
    private final List<Building> buildings;
    private final List<PlanetBuilding> kinds;
    private final List<Link> links;
    private final List<Route> routes;

    private PlanetTemplateRouting(PlanetTemplate template, PlanetChains chains) {
        this.chains = chains;
        buildings = template.buildings();
        kinds = buildings.stream().map(building -> chains.item(building.typeId()).building().orElse(null)).toList();
        links = new ArrayList<>(template.links());
        routes = new ArrayList<>(template.routes());
    }

    static PlanetTemplate repaired(PlanetTemplate template, PlanetChains chains) {
        PlanetTemplateRouting routing = new PlanetTemplateRouting(template, chains);
        routing.link();
        routing.route();
        return new PlanetTemplate(template.comment(), template.commandCenterLevel(), template.buildings(),
                List.copyOf(routing.links), List.copyOf(routing.routes));
    }

    // the stores a building can take an item from, or send it to
    static List<Integer> choices(PlanetTemplate template, PlanetChains chains, int item, boolean takes) {
        PlanetTemplateRouting routing = new PlanetTemplateRouting(template, chains);
        return takes && routing.isMadeHere(item) ? routing.storesThatGet(item) : routing.stores(kind -> true);
    }

    private void link() {
        int[] hops = hops(this::isStore);
        int[] group = groups();
        while (Arrays.stream(group).distinct().count() > 1) {
            Pair best = null;
            for (int one = 0; one < buildings.size(); one++) {
                for (int other = 0; other < one; other++) {
                    if (group[one] != group[other]) {
                        Pair pair = pair(one, other, Math.min(hops[one], hops[other]));
                        best = best == null || Pair.NEAREST.compare(pair, best) < 0 ? pair : best;
                    }
                }
            }
            links.add(hops[best.one()] < hops[best.other()] ? new Link(best.one(), best.other(), 0)
                    : new Link(best.other(), best.one(), 0));
            hops = hops(this::isStore);
            group = groups();
        }
    }

    private Pair pair(int one, int other, int hops) {
        double angle = angle(new Link(one, other, 0));
        return new Pair(one, other, hops >= PlanetTemplateWork.MOST_BETWEEN, Math.round(angle / AS_FAR), hops, angle);
    }

    private int[] groups() {
        int[] group = new int[buildings.size()];
        Arrays.fill(group, -1);
        for (int i = 0; i < group.length; i++) {
            if (group[i] < 0) {
                int first = i;
                int[] hops = hops(building -> building == first);
                for (int j = 0; j < group.length; j++) {
                    group[j] = hops[j] == NOWHERE ? group[j] : i;
                }
            }
        }
        return group;
    }

    private int[] hops(IntPredicate starts) {
        int[] hops = new int[buildings.size()];
        Arrays.fill(hops, NOWHERE);
        Deque<Integer> next = new ArrayDeque<>();
        IntStream.range(0, hops.length).filter(starts).forEach(start -> {
            hops[start] = 0;
            next.add(start);
        });
        while (!next.isEmpty()) {
            int at = next.remove();
            for (int beside : beside(at)) {
                if (hops[beside] == NOWHERE) {
                    hops[beside] = hops[at] + 1;
                    next.add(beside);
                }
            }
        }
        return hops;
    }

    private List<Integer> beside(int building) {
        return links.stream().filter(link -> link.from() == building || link.to() == building)
                .map(link -> link.from() == building ? link.to() : link.from()).toList();
    }

    private List<Integer> path(int from, int to) {
        int[] hops = hops(building -> building == to);
        List<Integer> path = new ArrayList<>(List.of(from));
        while (path.getLast() != to && hops[path.getLast()] != NOWHERE) {
            int at = path.getLast();
            path.add(beside(at).stream().min(Comparator.comparingInt(next -> hops[next])).orElseThrow());
        }
        return path.getLast() == to ? List.copyOf(path) : List.of(from, to);
    }

    private boolean isStore(int building) {
        return kinds.get(building) == PlanetBuilding.STORAGE || kinds.get(building) == PlanetBuilding.LAUNCHPAD;
    }

    private Integer product(int building) {
        Integer product = buildings.get(building).productId();
        PlanetBuilding kind = kinds.get(building);
        boolean isMade = product != null && kind != null && chains.tier(product).madeIn() == kind
                && (kind == PlanetBuilding.EXTRACTOR || chains.recipe(product) != null);
        return isMade ? product : null;
    }

    private Map<Integer, Integer> inputs(int building) {
        Integer product = product(building);
        return product == null || kinds.get(building) == PlanetBuilding.EXTRACTOR ? Map.of()
                : new TreeMap<>(chains.recipe(product).inputs());
    }

    private boolean isWorker(int building) {
        return kinds.get(building) == PlanetBuilding.EXTRACTOR || PlanetTemplateWork.isFactory(kinds.get(building));
    }

    private void route() {
        routes.removeIf(route -> isWorker(route.from())
                && !Integer.valueOf(route.typeId()).equals(product(route.from()))
                || isWorker(route.to()) && !inputs(route.to()).containsKey(route.typeId()));
        for (int i = 0; i < buildings.size(); i++) {
            send(i);
        }
        for (int i = 0; i < buildings.size(); i++) {
            int factory = i;
            inputs(i).forEach((item, units) -> take(factory, item, units));
        }
        routes.replaceAll(route -> isLinked(route) && !isTooFar(route) ? route : alongTheLinks(route));
        for (int i = 0; i < routes.size(); i++) {
            if (isTooFar(routes.get(i))) {
                shorten(routes.get(i));
                routes.set(i, alongTheLinks(routes.get(i)));
            }
        }
    }

    private Route alongTheLinks(Route route) {
        return new Route(path(route.from(), route.to()), route.typeId(), route.quantity());
    }

    private static boolean isTooFar(Route route) {
        return route.path().size() - 2 > PlanetTemplateWork.MOST_BETWEEN;
    }

    // one more link, the shortest that brings both ends near enough
    private void shorten(Route route) {
        int[] before = hops(building -> building == route.from());
        int[] after = hops(building -> building == route.to());
        IntStream.range(0, buildings.size()).boxed().flatMap(one -> IntStream.range(0, buildings.size())
                        .filter(other -> other != one && before[one] + after[other] <= PlanetTemplateWork.MOST_BETWEEN)
                        .mapToObj(other -> new Link(one, other, 0)))
                .min(Comparator.comparingDouble(this::angle)).ifPresent(links::add);
    }

    private double angle(Link link) {
        return buildings.get(link.from()).place().angle(buildings.get(link.to()).place());
    }

    private boolean isLinked(Route route) {
        return IntStream.range(1, route.path().size()).allMatch(step -> links.stream()
                .anyMatch(link -> link.joins(route.path().get(step - 1), route.path().get(step))));
    }

    private void send(int worker) {
        Integer product = product(worker);
        if (product == null || routes.stream().anyMatch(route -> route.from() == worker)) {
            return;
        }
        Stream<Integer> asOthers = routes.stream().filter(route -> route.typeId() == product && isStore(route.to()))
                .map(Route::to);
        long units = kinds.get(worker) == PlanetBuilding.EXTRACTOR
                ? (long) UNITS_PER_HEAD * buildings.get(worker).heads() : chains.recipe(product).outputQuantity();
        add(worker, nearest(worker, withUsual(product, asOthers)), product, units, true);
    }

    private void take(int factory, int item, int units) {
        boolean isMadeHere = isMadeHere(item);
        List<Integer> getting = storesThatGet(item);
        routes.removeIf(route -> route.to() == factory && route.typeId() == item && isStore(route.from())
                && isMadeHere && !getting.contains(route.from()));
        long arriving = routes.stream().filter(route -> route.to() == factory && route.typeId() == item)
                .mapToLong(Route::quantity).sum();
        if (arriving >= units) {
            return;
        }
        routes.removeIf(route -> route.to() == factory && route.typeId() == item);
        Stream<Integer> asOthers = routes.stream().filter(route -> route.typeId() == item && isStore(route.from())
                && product(factory).equals(product(route.to()))).map(Route::from);
        add(factory, nearest(factory, isMadeHere ? getting : withUsual(item, asOthers)), item, units, false);
    }

    private void add(int worker, Integer store, int item, long units, boolean sends) {
        if (store != null) {
            routes.add(new Route(sends ? path(worker, store) : path(store, worker), item, units));
        }
    }

    private boolean isMadeHere(int item) {
        return IntStream.range(0, buildings.size()).anyMatch(i -> Integer.valueOf(item).equals(product(i)));
    }

    private List<Integer> storesThatGet(int item) {
        return routes.stream().filter(route -> route.typeId() == item && isStore(route.to())).map(Route::to)
                .distinct().sorted().toList();
    }

    // what is extracted waits in a storage, so it never takes the room of what is made
    private List<Integer> withUsual(int item, Stream<Integer> asOthers) {
        PlanetBuilding usual = chains.tier(item) == PlanetTier.RAW ? PlanetBuilding.STORAGE : PlanetBuilding.LAUNCHPAD;
        List<Integer> stores = Stream.concat(stores(kind -> kind == usual).stream(), asOthers).distinct().toList();
        return stores.isEmpty() ? stores(kind -> true) : stores;
    }

    private List<Integer> stores(Predicate<PlanetBuilding> wanted) {
        return IntStream.range(0, buildings.size()).filter(i -> isStore(i) && wanted.test(kinds.get(i))).boxed()
                .toList();
    }

    private Integer nearest(int worker, List<Integer> stores) {
        int[] hops = hops(building -> building == worker);
        return stores.stream().min(Comparator.<Integer>comparingInt(store -> hops[store]).thenComparingDouble(store ->
                buildings.get(store).place().angle(buildings.get(worker).place()))).orElse(null);
    }
}
