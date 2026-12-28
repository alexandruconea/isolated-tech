package com.evefarm.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class MarketTree {

    public record Group(int id, Integer parentId, String name) {

        @Override
        public String toString() {
            return name;
        }
    }

    public record Item(int typeId, int groupId, String name, double volume) {

        @Override
        public String toString() {
            return name;
        }
    }

    private record Content(Group group, List<Group> groups, List<Item> items, int size, int oldest) {
    }

    private static final Comparator<Object> BY_NAME =
            Comparator.comparing(Object::toString, String.CASE_INSENSITIVE_ORDER);

    private final List<Group> top;
    private final Map<Integer, Content> contents = new LinkedHashMap<>();
    private final Map<Integer, Item> items = new LinkedHashMap<>();

    public MarketTree(Collection<Group> groups, Collection<Item> items) {
        Set<Integer> ids = groups.stream().map(Group::id).collect(Collectors.toSet());
        Map<Integer, List<Group>> groupsIn = new HashMap<>();
        groups.forEach(group -> groupsIn.computeIfAbsent(ids.contains(group.parentId()) ? group.parentId() : null,
                id -> new ArrayList<>()).add(group));
        top = filled(null, groupsIn, items.stream().collect(Collectors.groupingBy(Item::groupId)));
    }

    private List<Group> filled(Integer parentId, Map<Integer, List<Group>> groupsIn,
                               Map<Integer, List<Item>> itemsIn) {
        return groupsIn.getOrDefault(parentId, List.of()).stream().sorted(BY_NAME)
                .filter(group -> fill(group, groupsIn, itemsIn)).toList();
    }

    private boolean fill(Group group, Map<Integer, List<Group>> groupsIn, Map<Integer, List<Item>> itemsIn) {
        List<Group> inside = filled(group.id(), groupsIn, itemsIn);
        List<Item> here = itemsIn.getOrDefault(group.id(), List.of()).stream().sorted(BY_NAME).toList();
        if (inside.isEmpty() && here.isEmpty()) {
            return false;
        }
        here.forEach(item -> items.put(item.typeId(), item));
        contents.put(group.id(), new Content(group, inside, here,
                here.size() + inside.stream().mapToInt(this::size).sum(),
                IntStream.concat(here.stream().mapToInt(Item::typeId), inside.stream().mapToInt(this::oldestIn))
                        .min().orElseThrow()));
        return true;
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public List<Group> topGroups() {
        return top;
    }

    public List<Group> groups() {
        return contents.values().stream().map(Content::group).toList();
    }

    public Collection<Item> items() {
        return items.values();
    }

    public List<Group> groupsIn(Group group) {
        return contents.get(group.id()).groups();
    }

    public List<Item> itemsIn(Group group) {
        return contents.get(group.id()).items();
    }

    public List<Item> everythingIn(Group group) {
        return Stream.concat(groupsIn(group).stream().flatMap(inside -> everythingIn(inside).stream()),
                itemsIn(group).stream()).toList();
    }

    public int size(Group group) {
        return contents.get(group.id()).size();
    }

    public int oldestIn(Group group) {
        return contents.get(group.id()).oldest();
    }

    public Optional<Group> group(int groupId) {
        return Optional.ofNullable(contents.get(groupId)).map(Content::group);
    }

    public Optional<Item> item(int typeId) {
        return Optional.ofNullable(items.get(typeId));
    }

    public List<Group> pathTo(int groupId) {
        List<Group> path = new ArrayList<>();
        for (Content at = contents.get(groupId); at != null; at = contents.get(at.group().parentId())) {
            path.addFirst(at.group());
        }
        return path;
    }

    public List<Group> findGroups(String text, int most) {
        return matching(contents.values().stream().map(Content::group), text, most);
    }

    public List<Item> findItems(String text, int most) {
        return matching(items.values().stream(), text, most);
    }

    private static <T> List<T> matching(Stream<T> things, String text, int most) {
        String typed = text.strip().toLowerCase(Locale.ROOT);
        if (typed.isEmpty()) {
            return List.of();
        }
        List<String> words = List.of(typed.split("\\s+"));
        return things.filter(thing -> words.stream().allMatch(lowerCase(thing)::contains))
                .sorted(Comparator.comparing((T thing) -> !lowerCase(thing).startsWith(typed))
                        .thenComparing(thing -> thing.toString().length())
                        .thenComparing(BY_NAME))
                .limit(most)
                .toList();
    }

    private static String lowerCase(Object thing) {
        return thing.toString().toLowerCase(Locale.ROOT);
    }
}
