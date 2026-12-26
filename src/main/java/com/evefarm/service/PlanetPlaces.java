package com.evefarm.service;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetType;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarMap.Kind;
import com.evefarm.model.StarMap.Place;
import com.evefarm.model.StarSystem;
import com.evefarm.service.PlanetPlanner.Area;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public final class PlanetPlaces {

    private static final String POCHVEN = "Pochven";
    private static final String WORMHOLE_SPACE = "Wormhole space";

    public record Constellation(Place place, String region, List<PlanetSystem> systems) {

        public long count(PlanetType type) {
            return systems.stream().mapToLong(system -> system.count(type)).sum();
        }
    }

    public record Nearest(int rawTypeId, PlanetSystem system, Planet planet, int jumps) {
    }

    private record Known(StarMap map, List<Place> places, Map<Long, PlanetAtlas.Wormhole> wormholes) {
    }

    private final Supplier<StarMap> starMap;
    private volatile Known known;

    public PlanetPlaces(Supplier<StarMap> starMap) {
        this.starMap = starMap;
    }

    void prepare() {
        known();
    }

    private Known known() {
        StarMap map = starMap.get();
        Known current = known;
        if (current == null || current.map() != map) {
            current = read(map);
            known = current;
        }
        return current;
    }

    private static Known read(StarMap map) {
        List<Place> places = new ArrayList<>();
        Map<Long, Place> constellations = new LinkedHashMap<>();
        for (StarSystem system : map.systems()) {
            if (!PlanetAtlas.planetsOf(system.id()).isEmpty()) {
                places.add(new Place(Kind.SYSTEM, system.id(), system.name(),
                        system.securityText() + "  ·  " + system.region()));
                constellations.putIfAbsent(system.constellationId(), new Place(Kind.CONSTELLATION,
                        system.constellationId(), system.constellation(), "Constellation  ·  " + system.region()));
            }
        }
        places.addAll(constellations.values());
        Map<Long, PlanetAtlas.Wormhole> wormholes = new LinkedHashMap<>();
        for (PlanetAtlas.Wormhole wormhole : PlanetAtlas.wormholes()) {
            wormholes.put(wormhole.systemId(), wormhole);
            places.add(new Place(Kind.SYSTEM, wormhole.systemId(), wormhole.name(), wormhole.kind()));
        }
        return new Known(map, places, wormholes);
    }

    public List<Place> suggest(String text, int limit) {
        return StarMap.matching(known().places(), text, limit);
    }

    public Optional<Place> find(Kind kind, long id) {
        return known().places().stream().filter(place -> place.kind() == kind && place.id() == id).findFirst();
    }

    public Optional<PlanetSystem> system(long systemId) {
        Known now = known();
        PlanetAtlas.Wormhole wormhole = now.wormholes().get(systemId);
        return wormhole == null ? now.map().find(systemId).map(PlanetPlaces::system) : Optional.of(system(wormhole));
    }

    public Optional<Place> around(long systemId) {
        Known now = known();
        return now.wormholes().containsKey(systemId) ? find(Kind.SYSTEM, systemId)
                : now.map().find(systemId).flatMap(system -> find(Kind.CONSTELLATION, system.constellationId()));
    }

    public Area area(Place place, int jumpsAround) {
        Known now = known();
        PlanetAtlas.Wormhole wormhole = now.wormholes().get(place.id());
        if (wormhole != null) {
            return new Area(List.of(system(wormhole)), new int[][]{{0}});
        }
        StarMap map = now.map();
        int[] members = place.kind() == Kind.SYSTEM && jumpsAround > 0 ? around(map, place.id(), jumpsAround)
                : map.systemsOf(place);
        List<Integer> withPlanets = Arrays.stream(members).boxed()
                .filter(index -> !PlanetAtlas.planetsOf(map.system(index).id()).isEmpty())
                .sorted(Comparator.comparing(index -> map.system(index).name()))
                .toList();
        int[][] jumps = new int[withPlanets.size()][withPlanets.size()];
        for (int from = 0; from < withPlanets.size(); from++) {
            int[] all = map.jumpsFrom(withPlanets.get(from));
            for (int to = 0; to < withPlanets.size(); to++) {
                jumps[from][to] = all[withPlanets.get(to)];
            }
        }
        return new Area(withPlanets.stream().map(index -> system(map.system(index))).toList(), jumps);
    }

    public Map<Long, Integer> jumpsFrom(long systemId) {
        StarMap map = known().map();
        int from = map.indexOf(systemId);
        int[] jumps = from < 0 ? new int[0] : map.jumpsFrom(from);
        return IntStream.range(0, jumps.length).filter(index -> jumps[index] >= 0).boxed()
                .collect(Collectors.toMap(index -> map.system(index).id(), index -> jumps[index]));
    }

    public Optional<Nearest> nearest(Area area, int rawTypeId) {
        StarMap map = known().map();
        int[] closest = new int[map.size()];
        Arrays.fill(closest, Integer.MAX_VALUE);
        for (PlanetSystem system : area.systems()) {
            int from = map.indexOf(system.id());
            int[] jumps = from < 0 ? new int[0] : map.jumpsFrom(from);
            for (int to = 0; to < jumps.length; to++) {
                closest[to] = jumps[to] < 0 ? closest[to] : Math.min(closest[to], jumps[to]);
            }
        }
        return IntStream.range(0, closest.length)
                .filter(index -> closest[index] < Integer.MAX_VALUE
                        && !PlanetAtlas.isClosed(map.system(index).id()))
                .boxed()
                .sorted(Comparator.comparing(index -> closest[index]))
                .flatMap(index -> PlanetAtlas.planetsOf(map.system(index).id()).stream()
                        .filter(planet -> planet.type().has(rawTypeId)).limit(1)
                        .map(planet -> new Nearest(rawTypeId, system(map.system(index)), planet, closest[index])))
                .findFirst();
    }

    private static int[] around(StarMap map, long systemId, int most) {
        int center = map.indexOf(systemId);
        if (center < 0) {
            return new int[0];
        }
        int[] jumps = map.jumpsFrom(center);
        return IntStream.range(0, jumps.length)
                .filter(index -> jumps[index] >= 0 && jumps[index] <= most).toArray();
    }

    public List<Constellation> constellations() {
        Map<Long, List<PlanetSystem>> systems = new LinkedHashMap<>();
        Map<Long, StarSystem> members = new LinkedHashMap<>();
        for (StarSystem system : known().map().systems()) {
            PlanetSystem withPlanets = system(system);
            if (!withPlanets.planets().isEmpty()) {
                systems.computeIfAbsent(system.constellationId(), ignored -> new ArrayList<>()).add(withPlanets);
                members.putIfAbsent(system.constellationId(), system);
            }
        }
        return systems.entrySet().stream().map(entry -> {
            StarSystem member = members.get(entry.getKey());
            return new Constellation(new Place(Kind.CONSTELLATION, entry.getKey(), member.constellation(),
                    member.region()), member.region(), entry.getValue());
        }).toList();
    }

    private static PlanetSystem system(StarSystem system) {
        Space space = POCHVEN.equals(system.region()) ? Space.POCHVEN
                : system.isHighSecurity() ? Space.HIGH : system.isNullSecurity() ? Space.NULL : Space.LOW;
        return new PlanetSystem(system.id(), system.name(), system.securityText(), space, system.constellation(),
                system.region(), PlanetAtlas.isClosed(system.id()), PlanetAtlas.planetsOf(system.id()));
    }

    private static PlanetSystem system(PlanetAtlas.Wormhole wormhole) {
        return new PlanetSystem(wormhole.systemId(), wormhole.name(), wormhole.kind(), Space.WORMHOLE,
                wormhole.constellation(), WORMHOLE_SPACE, false, PlanetAtlas.planetsOf(wormhole.systemId()));
    }
}
