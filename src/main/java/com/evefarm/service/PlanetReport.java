package com.evefarm.service;

import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetPin;
import com.evefarm.model.PlanetSchematic;
import com.evefarm.util.DateUtil;
import com.evefarm.util.Text;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class PlanetReport {

    private static final Duration SOON_WITHIN = Duration.ofHours(24);
    private static final Duration HORIZON = Duration.ofDays(15);
    private static final Duration IDLE_FOR_GOOD = Duration.ofHours(24);
    private static final Duration LAST_CYCLES = Duration.ofHours(6);
    private static final Duration LEFTOVERS = Duration.ofHours(24);
    private static final double NEARLY_FULL = 0.95;

    public enum Kind { EXTRACTOR_IDLE, EXTRACTOR_ENDS, STORAGE_FULL, FACTORY_STOPS }

    public enum Urgency { NOW, SOON, LATER }

    public record Problem(Kind kind, Instant at, int count, int typeId) {

        public Urgency urgency(Instant time) {
            if (at == null || !at.isAfter(time)) {
                return Urgency.NOW;
            }
            return at.isAfter(time.plus(SOON_WITHIN)) ? Urgency.LATER : Urgency.SOON;
        }
    }

    public record Extractor(int productTypeId, long perHour, Instant started, Instant ends) {
    }

    public record Factories(int outputTypeId, int count, int producing, long perHour) {
    }

    public record Storage(long pinId, int typeId, double used, double capacity, Map<Integer, Long> contents) {
    }

    public record Snapshot(List<Extractor> extractors, List<Factories> factories, List<Storage> storages) {
    }

    public static String colonyName(PlanetColony colony) {
        return colony.planetName() == null || colony.planetName().isBlank()
                ? colony.systemName() + " (" + Text.titleCase(colony.planetType()) + ")"
                : colony.planetName();
    }

    public static Snapshot snapshot(PlanetColony colony, PlanetCatalog catalog, Instant at) {
        PlanetSimulator.State state = PlanetSimulator.run(colony, catalog, at);
        List<Extractor> extractors = new ArrayList<>();
        Map<Integer, int[]> factoryCounts = new LinkedHashMap<>();
        Map<Integer, PlanetSchematic> schematics = new LinkedHashMap<>();
        List<Storage> storages = new ArrayList<>();
        for (PlanetPin pin : colony.pins()) {
            PlanetSchematic schematic = catalog.schematic(pin.schematicId());
            PlanetItem item = catalog.item(pin.typeId());
            if (schematic != null) {
                schematics.put(schematic.schematicId(), schematic);
                int[] counts = factoryCounts.computeIfAbsent(schematic.schematicId(), ignored -> new int[2]);
                counts[0]++;
                if (state.producing().contains(pin.pinId())) {
                    counts[1]++;
                }
            } else if (extracts(pin, catalog)) {
                extractors.add(extractor(pin, at));
            } else if (item.isStorage()) {
                Map<Integer, Long> held = state.contentsOf(pin.pinId());
                if (!held.isEmpty() || item.groupId() != PlanetItem.COMMAND_CENTER_GROUP) {
                    storages.add(new Storage(pin.pinId(), pin.typeId(), volume(held, catalog), item.capacity(), held));
                }
            }
        }
        List<Factories> factories = new ArrayList<>();
        factoryCounts.forEach((schematicId, counts) -> {
            PlanetSchematic schematic = schematics.get(schematicId);
            factories.add(new Factories(schematic.outputTypeId(), counts[0], counts[1],
                    (long) counts[1] * schematic.outputQuantity() * 3600 / schematic.cycleSeconds()));
        });
        storages.sort(Comparator.comparing((Storage storage) -> storage.used() / storage.capacity()).reversed()
                .thenComparingLong(Storage::pinId));
        return new Snapshot(extractors, factories, storages);
    }

    public static List<Problem> problems(PlanetColony colony, PlanetCatalog catalog, Instant now) {
        Instant from = colony.lastUpdate() == null ? now : colony.lastUpdate();
        Instant end = (from.isAfter(now) ? from : now).plus(HORIZON);
        PlanetSimulator simulator = PlanetSimulator.start(colony, catalog, now);
        simulator.advance(now);
        PlanetSimulator.State current = simulator.state();
        simulator.forgetLosses();
        simulator.advance(end);
        PlanetSimulator.State later = simulator.state();

        List<Problem> problems = new ArrayList<>();
        Map<Instant, Integer> expiries = new TreeMap<>();
        int unprogrammed = 0;
        for (PlanetPin pin : colony.pins()) {
            if (catalog.schematic(pin.schematicId()) != null) {
                continue;
            }
            if (extracts(pin, catalog)) {
                if (pin.programmed()) {
                    expiries.merge(pin.expiryTime(), 1, Integer::sum);
                } else {
                    unprogrammed++;
                }
                continue;
            }
            PlanetItem item = catalog.item(pin.typeId());
            if (!item.isStorage()) {
                continue;
            }
            Instant lost = current.firstLoss().get(pin.pinId());
            boolean stillFull = lost != null
                    && volume(current.contentsOf(pin.pinId()), catalog) >= item.capacity() * NEARLY_FULL;
            Instant full = stillFull ? lost : later.firstLoss().get(pin.pinId());
            if (full != null) {
                problems.add(new Problem(Kind.STORAGE_FULL, full, 1, pin.typeId()));
            }
        }
        if (unprogrammed > 0) {
            problems.add(new Problem(Kind.EXTRACTOR_IDLE, null, unprogrammed, 0));
        }
        expiries.forEach((at, count) -> problems.add(new Problem(Kind.EXTRACTOR_ENDS, at, count, 0)));

        Instant firstExpiry = expiries.isEmpty() ? null : expiries.keySet().iterator().next();
        Map<Integer, List<Instant>> stopped = new LinkedHashMap<>();
        for (PlanetPin pin : colony.pins()) {
            PlanetSchematic schematic = catalog.schematic(pin.schematicId());
            if (schematic == null || later.producing().contains(pin.pinId())) {
                continue;
            }
            Instant at = later.lastFinished().getOrDefault(pin.pinId(), from);
            boolean explainedByExtractor = firstExpiry != null && !at.isBefore(firstExpiry.minus(LAST_CYCLES))
                    && !at.isAfter(firstExpiry.plus(LEFTOVERS));
            if (at.isBefore(end.minus(IDLE_FOR_GOOD)) && !explainedByExtractor) {
                stopped.computeIfAbsent(schematic.outputTypeId(), ignored -> new ArrayList<>()).add(at);
            }
        }
        stopped.forEach((typeId, times) -> problems.add(
                new Problem(Kind.FACTORY_STOPS, Collections.min(times), times.size(), typeId)));

        problems.sort(Comparator.comparing(Problem::at, Comparator.nullsFirst(Comparator.naturalOrder())));
        return problems;
    }

    public static String describe(Problem problem, PlanetCatalog catalog, Instant time) {
        boolean past = problem.urgency(time) == Urgency.NOW;
        String span = problem.at() == null ? "" : DateUtil.span(Duration.between(time, problem.at()));
        boolean one = problem.count() == 1;
        return switch (problem.kind()) {
            case EXTRACTOR_IDLE -> one ? "Extractor has no program" : problem.count() + " extractors have no program";
            case EXTRACTOR_ENDS -> {
                String who = one ? "Extractor" : problem.count() + " extractors";
                yield past ? who + " stopped " + span + " ago"
                        : who + (one ? " stops in " : " stop in ") + span;
            }
            case STORAGE_FULL -> storageName(catalog.item(problem.typeId()))
                    + (past ? " is full" : " full in " + span);
            case FACTORY_STOPS -> {
                String product = catalog.item(problem.typeId()).name();
                String who = one ? product + " factory" : problem.count() + " " + product + " factories";
                yield past ? who + (one ? " is idle" : " are idle")
                        : who + (one ? " runs" : " run") + " out of inputs in " + span;
            }
        };
    }

    public static String storageName(PlanetItem item) {
        return switch (item.groupId()) {
            case PlanetItem.LAUNCHPAD_GROUP -> "Launchpad";
            case PlanetItem.STORAGE_GROUP -> "Storage facility";
            case PlanetItem.COMMAND_CENTER_GROUP -> "Command center";
            default -> item.name();
        };
    }

    public static double volume(Map<Integer, Long> contents, PlanetCatalog catalog) {
        return contents.entrySet().stream()
                .mapToDouble(entry -> entry.getValue() * catalog.item(entry.getKey()).volume())
                .sum();
    }

    private static boolean extracts(PlanetPin pin, PlanetCatalog catalog) {
        return pin.extractor() != null || catalog.item(pin.typeId()).isExtractor();
    }

    private static Extractor extractor(PlanetPin pin, Instant at) {
        if (!pin.programmed()) {
            return new Extractor(0, 0, null, null);
        }
        PlanetPin.Program program = pin.extractor();
        long perHour = 0;
        if (at.isBefore(pin.expiryTime())) {
            long elapsed = Duration.between(pin.installTime(), at).getSeconds() / program.cycleSeconds();
            long cycle = Math.max(0, Math.min(elapsed, PlanetSimulator.cycles(pin) - 1));
            perHour = PlanetSimulator.extractorOutput(program.quantityPerCycle(), program.cycleSeconds(), cycle)
                    * 3600 / program.cycleSeconds();
        }
        return new Extractor(program.productTypeId(), perHour, pin.installTime(), pin.expiryTime());
    }

    private PlanetReport() {
    }
}
