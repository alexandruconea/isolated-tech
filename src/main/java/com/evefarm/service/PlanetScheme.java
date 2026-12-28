package com.evefarm.service;

import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class PlanetScheme {

    public sealed interface Node {
    }

    public record Kind(PlanetType type) implements Node {
    }

    public record Item(int typeId) implements Node {
    }

    public record Link(Node from, Node to) {
    }

    private final PlanetChains chains;
    private final List<List<Node>> columns;
    private final List<Link> links = new ArrayList<>();
    private final Map<Node, List<Node>> madeFrom = new HashMap<>();
    private final Map<Node, List<Node>> usedIn = new HashMap<>();

    public PlanetScheme(PlanetChains chains) {
        this.chains = chains;
        List<Node> types = Arrays.stream(PlanetType.values()).<Node>map(Kind::new).toList();
        List<Node> raws = items(PlanetTier.RAW).stream().filter(raw -> !chains.usedIn(typeId(raw)).isEmpty()).toList();
        for (PlanetType type : PlanetType.values()) {
            raws.stream().filter(raw -> type.has(typeId(raw))).forEach(raw -> link(new Kind(type), raw));
        }
        for (PlanetTier tier : PlanetTier.values()) {
            for (Node item : items(tier)) {
                if (chains.recipe(typeId(item)) != null) {
                    chains.recipe(typeId(item)).inputs().keySet().stream().sorted()
                            .forEach(input -> link(new Item(input), item));
                }
            }
        }
        columns = raws.isEmpty() ? List.of() : ordered(types, raws);
    }

    private List<Node> items(PlanetTier tier) {
        return chains.items(tier).stream().map(PlanetItem::typeId).<Node>map(Item::new).toList();
    }

    private static int typeId(Node item) {
        return ((Item) item).typeId();
    }

    private void link(Node from, Node to) {
        links.add(new Link(from, to));
        usedIn.computeIfAbsent(from, ignored -> new ArrayList<>()).add(to);
        madeFrom.computeIfAbsent(to, ignored -> new ArrayList<>()).add(from);
    }

    private List<List<Node>> ordered(List<Node> types, List<Node> raws) {
        Map<Node, Node> processed = raws.stream().collect(Collectors.toMap(raw -> raw,
                raw -> usedIn.get(raw).getFirst()));
        Map<Node, Node> rawOf = processed.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getValue, Map.Entry::getKey));
        Map<Node, List<Node>> linked = new HashMap<>();
        links.stream().filter(link -> !link.to().equals(processed.get(link.from()))).forEach(link -> {
            Node from = rawOf.getOrDefault(link.from(), link.from());
            linked.computeIfAbsent(from, ignored -> new ArrayList<>()).add(link.to());
            linked.computeIfAbsent(link.to(), ignored -> new ArrayList<>()).add(from);
        });
        List<List<Node>> ordered = new ArrayList<>(StraightLines.order(
                List.of(types, raws, items(PlanetTier.P2), items(PlanetTier.P3), items(PlanetTier.P4)), linked));
        ordered.add(PlanetTier.P1.ordinal() + 1, ordered.get(1).stream().map(processed::get).toList());
        return ordered;
    }

    public List<List<Node>> columns() {
        return columns;
    }

    public List<Link> links() {
        return links;
    }

    public Set<Node> madeFrom(Node node) {
        return reached(node, madeFrom);
    }

    public Set<Node> goesInto(Node node) {
        return switch (node) {
            case Kind(PlanetType type) -> reached(node, usedIn).stream()
                    .filter(item -> type.resources().containsAll(chains.raws(typeId(item))))
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            case Item item -> reached(item, usedIn);
        };
    }

    private static Set<Node> reached(Node from, Map<Node, List<Node>> next) {
        Set<Node> reached = new LinkedHashSet<>();
        List<Node> open = new ArrayList<>(next.getOrDefault(from, List.of()));
        while (!open.isEmpty()) {
            Node node = open.removeLast();
            if (reached.add(node)) {
                open.addAll(next.getOrDefault(node, List.of()));
            }
        }
        return reached;
    }
}
