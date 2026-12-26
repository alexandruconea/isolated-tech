package com.evefarm.service;

import com.evefarm.model.Planet;
import com.evefarm.model.PlanetType;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class PlanetAtlas {

    public record Wormhole(long systemId, String name, String constellation) {

        public String kind() {
            return "C" + (constellation.charAt(0) - 'A' + 1);
        }
    }

    private static final Map<Long, String> PLANETS = read("/planets/planets.txt").stream()
            .map(line -> line.split(" ", 2))
            .collect(Collectors.toUnmodifiableMap(parts -> Long.valueOf(parts[0]), parts -> parts[1]));
    private static final List<Wormhole> WORMHOLES = read("/planets/wormholes.txt").stream()
            .map(line -> line.split("\t"))
            .map(parts -> new Wormhole(Long.parseLong(parts[0]), parts[1], parts[2]))
            .toList();
    private static final Set<Long> CLOSED = Set.of(30_000_142L, 30_001_409L, 30_001_426L, 30_002_187L, 30_002_510L,
            30_002_528L, 30_002_545L, 30_002_656L, 30_002_657L, 30_002_659L, 30_002_734L, 30_002_739L, 30_002_783L,
            30_002_792L, 30_002_819L, 30_004_969L, 30_005_001L, 30_045_329L);

    static Collection<Long> systems() {
        return PLANETS.keySet();
    }

    public static List<Wormhole> wormholes() {
        return WORMHOLES;
    }

    public static boolean isClosed(long systemId) {
        return CLOSED.contains(systemId);
    }

    public static List<Planet> planetsOf(long systemId) {
        String line = PLANETS.get(systemId);
        if (line == null) {
            return List.of();
        }
        List<Planet> planets = new ArrayList<>();
        String[] numbered = line.split(" ");
        for (int i = 0; i < numbered.length; i++) {
            int number = i + 1;
            String planet = numbered[i];
            PlanetType.ofLetter(planet.charAt(0)).ifPresent(type -> planets.add(
                    new Planet(systemId, number, type, Integer.parseInt(planet.substring(1)) * 10)));
        }
        return planets;
    }

    private static List<String> read(String resource) {
        try (InputStream in = PlanetAtlas.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException(resource + " is missing");
            }
            return new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't read the planets of New Eden", e);
        }
    }

    private PlanetAtlas() {
    }
}
