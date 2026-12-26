package com.evefarm.service;

import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetPin;
import com.evefarm.model.PlanetRoute;
import com.evefarm.model.PlanetSchematic;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

final class PlanetSimulator {

    record State(Map<Long, Map<Integer, Long>> contents, Set<Long> producing, Map<Long, Instant> lastFinished,
                 Map<Long, Instant> firstLoss) {

        Map<Integer, Long> contentsOf(long pinId) {
            return contents.getOrDefault(pinId, Map.of());
        }
    }

    private enum Step { FACTORY_DONE, EXTRACTION }

    private record Event(Instant at, Step step, long pinId, int typeId, long amount) {
    }

    private static final double DECAY_PER_BAR = 0.012;
    private static final double NOISE_FACTOR = 0.8;
    private static final double BAR_SECONDS = 900;
    private static final long MAX_CYCLES = 100_000;
    private static final double SECONDS_PER_DAY = 86_400;
    private static final double LONGEST_PROGRAM_DAYS = 14;

    private final PlanetCatalog catalog;
    private final Map<Long, Map<Integer, Long>> contents = new HashMap<>();
    private final Map<Long, PlanetSchematic> factories = new TreeMap<>();
    private final Map<Long, Double> capacity = new HashMap<>();
    private final Map<Long, Double> used = new HashMap<>();
    private final Map<Long, List<PlanetRoute>> outgoing = new HashMap<>();
    private final Map<Long, List<PlanetRoute>> incoming = new HashMap<>();
    private final Set<Long> busy = new HashSet<>();
    private final Map<Long, Instant> lastFinished = new HashMap<>();
    private final Map<Long, Instant> firstLoss = new HashMap<>();
    private final PriorityQueue<Event> events = new PriorityQueue<>(
            Comparator.comparing(Event::at).thenComparing(Event::step).thenComparingLong(Event::pinId));

    static long extractorOutput(int quantityPerCycle, int cycleSeconds, long cycle) {
        double barWidth = cycleSeconds / BAR_SECONDS;
        double t = (cycle + 0.5) * barWidth;
        double decayed = quantityPerCycle / (1 + t * DECAY_PER_BAR);
        double phase = Math.pow(quantityPerCycle, 0.7);
        double noise = Math.max(
                (Math.cos(phase + t / 12) + Math.cos(phase / 2 + t / 5) + Math.cos(t / 2)) / 3, 0);
        return (long) Math.floor(barWidth * decayed * (1 + NOISE_FACTOR * noise));
    }

    static double shareOfOneDayProgram(double days) {
        return averageDecay(Math.min(days, LONGEST_PROGRAM_DAYS)) / averageDecay(1);
    }

    private static double averageDecay(double days) {
        double decay = days * SECONDS_PER_DAY / BAR_SECONDS * DECAY_PER_BAR;
        return Math.log1p(decay) / decay;
    }

    static long cycles(PlanetPin pin) {
        long seconds = Duration.between(pin.installTime(), pin.expiryTime()).getSeconds();
        return Math.max(0, Math.min(MAX_CYCLES, seconds / pin.extractor().cycleSeconds()));
    }

    static State run(PlanetColony colony, PlanetCatalog catalog, Instant until) {
        PlanetSimulator simulator = start(colony, catalog, until);
        simulator.advance(until);
        return simulator.state();
    }

    static PlanetSimulator start(PlanetColony colony, PlanetCatalog catalog, Instant fallbackStart) {
        PlanetSimulator simulator = new PlanetSimulator(colony, catalog);
        simulator.schedule(colony.pins(), colony.lastUpdate() == null ? fallbackStart : colony.lastUpdate());
        return simulator;
    }

    private PlanetSimulator(PlanetColony colony, PlanetCatalog catalog) {
        this.catalog = catalog;
        for (PlanetPin pin : colony.pins()) {
            Map<Integer, Long> held = new HashMap<>(pin.contents());
            contents.put(pin.pinId(), held);
            PlanetSchematic schematic = catalog.schematic(pin.schematicId());
            if (schematic != null) {
                factories.put(pin.pinId(), schematic);
                continue;
            }
            PlanetItem item = catalog.item(pin.typeId());
            if (item.isStorage()) {
                capacity.put(pin.pinId(), item.capacity());
                used.put(pin.pinId(), held.entrySet().stream()
                        .mapToDouble(entry -> entry.getValue() * catalog.item(entry.getKey()).volume())
                        .sum());
            }
        }
        List<PlanetRoute> routes = new ArrayList<>(colony.routes());
        routes.sort(Comparator.comparingLong(PlanetRoute::routeId));
        for (PlanetRoute route : routes) {
            outgoing.computeIfAbsent(route.sourcePinId(), ignored -> new ArrayList<>()).add(route);
            incoming.computeIfAbsent(route.destinationPinId(), ignored -> new ArrayList<>()).add(route);
        }
    }

    private void schedule(List<PlanetPin> pins, Instant from) {
        for (PlanetPin pin : pins) {
            PlanetSchematic schematic = factories.get(pin.pinId());
            if (schematic != null) {
                if (pin.lastCycleStart() != null) {
                    Instant done = pin.lastCycleStart().plusSeconds(schematic.cycleSeconds());
                    if (done.isAfter(from)) {
                        busy.add(pin.pinId());
                        events.add(new Event(done, Step.FACTORY_DONE, pin.pinId(), 0, 0));
                    } else {
                        lastFinished.put(pin.pinId(), done);
                    }
                }
            } else if (pin.programmed()) {
                scheduleExtraction(pin, from);
            }
        }
        for (long factory : factories.keySet()) {
            tryStart(factory, from);
        }
    }

    private void scheduleExtraction(PlanetPin pin, Instant from) {
        PlanetPin.Program program = pin.extractor();
        long elapsed = Duration.between(pin.installTime(), from).getSeconds() / program.cycleSeconds();
        long total = cycles(pin);
        for (long cycle = Math.max(0, elapsed); cycle < total; cycle++) {
            Instant done = pin.installTime().plusSeconds((cycle + 1) * program.cycleSeconds());
            if (done.isAfter(from)) {
                events.add(new Event(done, Step.EXTRACTION, pin.pinId(), program.productTypeId(),
                        extractorOutput(program.quantityPerCycle(), program.cycleSeconds(), cycle)));
            }
        }
    }

    void advance(Instant until) {
        while (!events.isEmpty() && !events.peek().at().isAfter(until)) {
            Event event = events.poll();
            if (event.step() == Step.FACTORY_DONE) {
                PlanetSchematic schematic = factories.get(event.pinId());
                busy.remove(event.pinId());
                lastFinished.put(event.pinId(), event.at());
                send(event.pinId(), schematic.outputTypeId(), schematic.outputQuantity(), event.at());
                tryStart(event.pinId(), event.at());
            } else {
                send(event.pinId(), event.typeId(), event.amount(), event.at());
            }
        }
    }

    void forgetLosses() {
        firstLoss.clear();
    }

    State state() {
        Map<Long, Map<Integer, Long>> held = new HashMap<>();
        contents.forEach((pinId, amounts) -> held.put(pinId, amounts.entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue))));
        return new State(held, Set.copyOf(busy), Map.copyOf(lastFinished), Map.copyOf(firstLoss));
    }

    private void send(long source, int typeId, long amount, Instant now) {
        long left = amount;
        Long full = null;
        for (PlanetRoute route : destinations(source, typeId)) {
            if (left <= 0) {
                break;
            }
            long offer = Math.min(left, route.quantity());
            long destination = route.destinationPinId();
            if (factories.containsKey(destination)) {
                left -= feed(destination, typeId, offer, now);
            } else if (capacity.containsKey(destination)) {
                long taken = store(destination, typeId, offer, now);
                left -= taken;
                if (taken < offer && full == null) {
                    full = destination;
                }
            }
        }
        if (left > 0 && full != null) {
            firstLoss.putIfAbsent(full, now);
        }
    }

    private List<PlanetRoute> destinations(long source, int typeId) {
        return outgoing.getOrDefault(source, List.of()).stream()
                .filter(route -> route.typeId() == typeId)
                .sorted(Comparator
                        .comparing((PlanetRoute route) -> !factories.containsKey(route.destinationPinId()))
                        .thenComparingDouble(route -> fill(route.destinationPinId(), typeId))
                        .thenComparingLong(PlanetRoute::routeId))
                .toList();
    }

    private double fill(long pinId, int typeId) {
        PlanetSchematic schematic = factories.get(pinId);
        Integer need = schematic == null ? null : schematic.inputs().get(typeId);
        return need == null ? 0 : contents.get(pinId).getOrDefault(typeId, 0L) / (double) need;
    }

    private long feed(long factory, int typeId, long offer, Instant now) {
        Integer need = factories.get(factory).inputs().get(typeId);
        if (need == null) {
            return 0;
        }
        long taken = Math.min(offer, Math.max(0, need - contents.get(factory).getOrDefault(typeId, 0L)));
        if (taken > 0) {
            contents.get(factory).merge(typeId, taken, Long::sum);
            tryStart(factory, now);
        }
        return taken;
    }

    private long store(long storage, int typeId, long offer, Instant now) {
        double volume = catalog.item(typeId).volume();
        double free = Math.max(0, capacity.get(storage) - used.get(storage));
        long taken = volume <= 0 ? offer : Math.min(offer, (long) Math.floor(free / volume + 1e-6));
        if (taken > 0) {
            contents.get(storage).merge(typeId, taken, Long::sum);
            used.merge(storage, taken * volume, Double::sum);
            for (PlanetRoute route : outgoing.getOrDefault(storage, List.of())) {
                if (route.typeId() == typeId && factories.containsKey(route.destinationPinId())) {
                    tryStart(route.destinationPinId(), now);
                }
            }
        }
        return taken;
    }

    private void tryStart(long factory, Instant now) {
        if (busy.contains(factory)) {
            return;
        }
        PlanetSchematic schematic = factories.get(factory);
        Map<Integer, Long> buffer = contents.get(factory);
        pull(factory, schematic);
        boolean supplied = schematic.inputs().entrySet().stream()
                .allMatch(input -> buffer.getOrDefault(input.getKey(), 0L) >= input.getValue());
        if (!supplied) {
            return;
        }
        schematic.inputs().forEach((typeId, need) -> buffer.merge(typeId, (long) -need, Long::sum));
        busy.add(factory);
        events.add(new Event(now.plusSeconds(schematic.cycleSeconds()), Step.FACTORY_DONE, factory, 0, 0));
        pull(factory, schematic);
    }

    private void pull(long factory, PlanetSchematic schematic) {
        Map<Integer, Long> buffer = contents.get(factory);
        for (Map.Entry<Integer, Integer> input : schematic.inputs().entrySet()) {
            int typeId = input.getKey();
            long missing = input.getValue() - buffer.getOrDefault(typeId, 0L);
            for (PlanetRoute route : incoming.getOrDefault(factory, List.of())) {
                long source = route.sourcePinId();
                if (missing <= 0 || route.typeId() != typeId || !capacity.containsKey(source)) {
                    continue;
                }
                long stock = contents.get(source).getOrDefault(typeId, 0L);
                long amount = Math.min(missing, Math.min(route.quantity(), stock));
                if (amount > 0) {
                    contents.get(source).merge(typeId, -amount, Long::sum);
                    used.merge(source, -amount * catalog.item(typeId).volume(), Double::sum);
                    buffer.merge(typeId, amount, Long::sum);
                    missing -= amount;
                }
            }
        }
    }
}
