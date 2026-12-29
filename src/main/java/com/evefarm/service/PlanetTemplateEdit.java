package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.model.PlanetTemplate.Place;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.evefarm.model.PlanetBuilding.EXTRACTOR;
import static com.evefarm.model.PlanetBuilding.LAUNCHPAD;
import static com.evefarm.model.PlanetBuilding.STORAGE;

// the changes a player can make to a template; each one gives a new template whose links and routes are right again
public final class PlanetTemplateEdit {

    public static final int MOST_HEADS = ColonyDesign.HEADS_PER_EXTRACTOR;

    private final PlanetChains chains;
    private final Map<PlanetType, Map<PlanetBuilding, Integer>> types = new EnumMap<>(PlanetType.class);

    public PlanetTemplateEdit(PlanetChains chains) {
        this.chains = chains;
        for (PlanetType type : PlanetType.values()) {
            types.put(type, chains.buildings(type));
        }
    }

    public PlanetTemplate empty(String name, int level, PlanetType type) {
        Place middle = PlanetTemplateGround.MIDDLE;
        return new PlanetTemplate(name, level, List.of(new Building(types.get(type).get(LAUNCHPAD), middle.latitude(),
                middle.longitude(), 0, null)), List.of(), List.of());
    }

    public PlanetTemplateWork work(PlanetTemplate template) {
        return new PlanetTemplateWork(template, chains);
    }

    public PlanetTemplate named(PlanetTemplate template, String name, int level) {
        return new PlanetTemplate(name, level, template.buildings(), template.links(), template.routes());
    }

    // a planet like most of them, for when none was chosen
    public static Planet usualPlanet(PlanetType type) {
        return new Planet(0, 0, type, PlanetTemplateMaker.USUAL_RADIUS);
    }

    public Integer typeId(PlanetBuilding kind, PlanetType type) {
        return types.get(type).get(kind);
    }

    public boolean canBuild(PlanetBuilding kind, PlanetType type) {
        return types.get(type).containsKey(kind);
    }

    public PlanetType planetOf(PlanetTemplate template) {
        return Stream.of(PlanetType.values()).max(Comparator.comparingLong(type -> template.buildings().stream()
                .filter(building -> types.get(type).containsValue(building.typeId())).count())).orElseThrow();
    }

    // the same colony on another kind of planet; what can't be built there stays as it is
    public PlanetTemplate on(PlanetTemplate template, PlanetType type) {
        return withBuildings(template, building -> building.ofType(kind(building).map(types.get(type)::get)
                .orElse(building.typeId())));
    }

    private Optional<PlanetBuilding> kind(Building building) {
        return chains.item(building.typeId()).building();
    }

    private static PlanetTemplate withBuildings(PlanetTemplate template, Function<Building, Building> changed) {
        return new PlanetTemplate(template.comment(), template.commandCenterLevel(),
                template.buildings().stream().map(changed).toList(), template.links(), template.routes());
    }

    private PlanetTemplate repaired(PlanetTemplate template, List<Building> buildings, List<Link> links,
                                    List<Route> routes) {
        return PlanetTemplateRouting.repaired(new PlanetTemplate(template.comment(), template.commandCenterLevel(),
                buildings, links, routes), chains);
    }

    // where a building lands when it is let go there; without an index it is a new one
    public Place landing(PlanetTemplate template, Integer moved, Place wanted) {
        return PlanetTemplateGround.nearest(others(template, moved), wanted);
    }

    private static List<Building> others(PlanetTemplate template, Integer without) {
        return IntStream.range(0, template.buildings().size()).filter(i -> !Integer.valueOf(i).equals(without))
                .mapToObj(template.buildings()::get).toList();
    }

    // the last one of the new template; without a place it stands beside the store with the least to do
    public PlanetTemplate add(PlanetTemplate template, PlanetBuilding kind, PlanetType type, Place wanted) {
        Place place = landing(template, null, wanted != null ? wanted : freest(template, kind));
        Integer product = usual(template, kind, type);
        int heads = kind != EXTRACTOR ? 0 : template.buildings().stream().mapToInt(Building::heads)
                .filter(count -> count > 0).findFirst().orElse(MOST_HEADS);
        List<Building> buildings = new ArrayList<>(template.buildings());
        buildings.add(new Building(types.get(type).get(kind), place.latitude(), place.longitude(), heads, product));
        return repaired(template, List.copyOf(buildings), template.links(), template.routes());
    }

    // the extractor gets as many heads as there is room for, all of them when there is none
    public PlanetTemplate withRoom(PlanetTemplate template, int extractor, CommandCenter commandCenter,
                                   int radiusKm) {
        PlanetTemplateWork work = work(template);
        int own = template.buildings().get(extractor).heads();
        for (int fewer = own; fewer > 0; fewer--) {
            int all = template.heads() - own + fewer;
            if (work.cpu(radiusKm, all) <= commandCenter.cpu() && work.power(radiusKm, all) <= commandCenter.power()) {
                return heads(template, Set.of(extractor), fewer);
            }
        }
        return template;
    }

    private Place freest(PlanetTemplate template, PlanetBuilding kind) {
        PlanetBuilding wanted = kind == EXTRACTOR ? STORAGE : LAUNCHPAD;
        return IntStream.range(0, template.buildings().size()).filter(i -> kind(template.buildings().get(i))
                        .filter(store -> store.capacity() > 0).isPresent()).boxed()
                .min(Comparator.<Integer, Boolean>comparing(i -> kind(template.buildings().get(i)).orElse(null)
                        != wanted).thenComparingLong(i -> template.routes().stream()
                        .filter(route -> route.from() == i || route.to() == i).count()))
                .map(i -> template.buildings().get(i).place())
                .orElseGet(() -> template.buildings().isEmpty() ? PlanetTemplateGround.MIDDLE
                        : template.buildings().getFirst().place());
    }

    // what is missing first, then what the others like it make
    private Integer usual(PlanetTemplate template, PlanetBuilding kind, PlanetType type) {
        List<Integer> possible = products(kind, type).stream().map(PlanetItem::typeId).toList();
        Set<Integer> made = template.buildings().stream().map(Building::productId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Integer> needed = made.stream().map(chains::recipe).filter(Objects::nonNull)
                .flatMap(recipe -> recipe.inputs().keySet().stream()).collect(Collectors.toSet());
        Predicate<Integer> isMissing = item -> needed.contains(item) && !made.contains(item);
        Predicate<Integer> usesWhatIsThere = item -> chains.recipe(item) != null && !made.contains(item)
                && chains.recipe(item).inputs().keySet().stream().allMatch(input -> made.contains(input)
                && !needed.contains(input));
        return first(possible, isMissing).or(() -> first(possible, usesWhatIsThere)).or(() -> template.buildings()
                .stream().filter(building -> kind(building).orElse(null) == kind).map(Building::productId)
                .filter(possible::contains).reduce((one, other) -> other)).orElse(null);
    }

    private static Optional<Integer> first(List<Integer> items, Predicate<Integer> wanted) {
        return items.stream().filter(wanted).findFirst();
    }

    public PlanetTemplate move(PlanetTemplate template, int moved, Place wanted) {
        Place place = landing(template, moved, wanted);
        List<Building> buildings = new ArrayList<>(template.buildings());
        buildings.set(moved, buildings.get(moved).at(place));
        boolean isStore = kind(buildings.get(moved)).filter(kind -> kind.capacity() > 0).isPresent();
        return repaired(template, List.copyOf(buildings),
                template.links().stream().filter(link -> link.from() != moved && link.to() != moved).toList(),
                template.routes().stream().filter(route -> isStore || route.from() != moved && route.to() != moved)
                        .toList());
    }

    public PlanetTemplate remove(PlanetTemplate template, Set<Integer> removed) {
        List<Integer> kept = IntStream.range(0, template.buildings().size()).filter(i -> !removed.contains(i)).boxed()
                .toList();
        return repaired(template, kept.stream().map(template.buildings()::get).toList(),
                template.links().stream().filter(link -> kept.contains(link.from()) && kept.contains(link.to()))
                        .map(link -> new Link(kept.indexOf(link.from()), kept.indexOf(link.to()), link.level()))
                        .toList(),
                template.routes().stream().filter(route -> kept.contains(route.from()) && kept.contains(route.to()))
                        .map(route -> new Route((kept.containsAll(route.path()) ? route.path()
                                : List.of(route.from(), route.to())).stream().map(kept::indexOf).toList(),
                                route.typeId(), route.quantity())).toList());
    }

    public List<PlanetItem> products(PlanetBuilding kind, PlanetType type) {
        return kind == EXTRACTOR
                ? chains.items(PlanetTier.RAW).stream().filter(item -> type.has(item.typeId())).toList()
                : Stream.of(PlanetTier.values()).filter(tier -> tier.madeIn() == kind)
                .flatMap(tier -> chains.items(tier).stream()).filter(item -> chains.recipe(item.typeId()) != null)
                .toList();
    }

    public PlanetTemplate make(PlanetTemplate template, Set<Integer> buildings, Integer product) {
        return changed(template, buildings, building -> building.making(product));
    }

    public PlanetTemplate heads(PlanetTemplate template, Set<Integer> extractors, int heads) {
        List<Route> routes = template.routes().stream().map(route -> {
            int before = template.buildings().get(route.from()).heads();
            return before == 0 || !extractors.contains(route.from()) ? route : new Route(route.path(), route.typeId(),
                    Math.max(1, Math.round(route.quantity() * heads / (double) before)));
        }).toList();
        return changed(new PlanetTemplate(template.comment(), template.commandCenterLevel(), template.buildings(),
                template.links(), routes), extractors, building -> building.with(heads));
    }

    private PlanetTemplate changed(PlanetTemplate template, Set<Integer> chosen, Function<Building, Building> change) {
        List<Building> buildings = IntStream.range(0, template.buildings().size()).mapToObj(i -> chosen.contains(i)
                ? change.apply(template.buildings().get(i)) : template.buildings().get(i)).toList();
        return repaired(template, buildings, template.links(), template.routes());
    }

    public List<Integer> storesFor(PlanetTemplate template, int item, boolean takes) {
        return PlanetTemplateRouting.choices(template, chains, item, takes);
    }

    public PlanetTemplate use(PlanetTemplate template, Set<Integer> workers, int item, boolean takes, int store) {
        Map<Integer, Long> units = new TreeMap<>();
        List<Route> routes = new ArrayList<>();
        for (Route route : template.routes()) {
            int worker = takes ? route.to() : route.from();
            if (route.typeId() == item && workers.contains(worker)) {
                units.merge(worker, route.quantity(), Long::sum);
            } else {
                routes.add(route);
            }
        }
        units.forEach((worker, quantity) -> routes.add(new Route(takes ? List.of(store, worker)
                : List.of(worker, store), item, quantity)));
        return repaired(template, template.buildings(), template.links(), routes);
    }
}
