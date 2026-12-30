package com.evefarm.ui;

import com.evefarm.model.StarMap;
import com.evefarm.service.CharacterLocationService;
import com.evefarm.service.CharacterLocationService.Located;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.ui.base.BackgroundLoader;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

final class StarMapPilots {

    private final CharacterLocationService locationService;
    private final ItemIconService icons;
    private final AtomicInteger generation = new AtomicInteger();
    private List<Located> located = List.of();
    private Located followed;
    private boolean notFound;
    private Map<Integer, List<StarMapView.Pilot>> pilots = Map.of();
    private List<String> notAllowed = List.of();

    StarMapPilots(CharacterLocationService locationService, ItemIconService icons) {
        this.locationService = locationService;
        this.icons = icons;
    }

    List<Located> located() {
        return located;
    }

    Located followed() {
        return followed;
    }

    boolean notFound() {
        return notFound;
    }

    Map<Integer, List<StarMapView.Pilot>> bySystem() {
        return pilots;
    }

    List<String> namesIn(int system) {
        return pilots.getOrDefault(system, List.of()).stream().map(StarMapView.Pilot::name).toList();
    }

    void leaveMap() {
        pilots = Map.of();
        followed = null;
    }

    void locate(boolean wanted, Runnable next) {
        if (!wanted) {
            generation.incrementAndGet();
            located = List.of();
            next.run();
            return;
        }
        BackgroundLoader.load(generation, locationService::locate, found -> {
            located = found;
            next.run();
        }, "where your characters are");
    }

    void followAnew() {
        followed = null;
        notFound = false;
    }

    Long follow(Located found) {
        Long before = followed == null ? null : followed.systemId();
        followed = found.systemId() == null && found.allowed() && before != null ? followed : found;
        notFound = found.systemId() == null && found.allowed();
        return before;
    }

    void place(StarMap map, boolean everyoneShown) {
        Map<Integer, List<StarMapView.Pilot>> bySystem = new HashMap<>();
        List<Located> everyone = everyone(everyoneShown);
        for (Located found : everyone) {
            int system = found.systemId() == null ? -1 : map.indexOf(found.systemId());
            if (system >= 0) {
                bySystem.computeIfAbsent(system, i -> new ArrayList<>()).add(new StarMapView.Pilot(
                        found.character().characterName(),
                        icons.drawnImage(EveImage.portrait(found.character().characterId()),
                                StarMapView.PORTRAIT)));
            }
        }
        pilots = bySystem;
        notAllowed = everyone.stream().filter(found -> !found.allowed())
                .map(found -> found.character().characterName()).toList();
    }

    private List<Located> everyone(boolean everyoneShown) {
        List<Located> shown = everyoneShown ? located : List.of();
        return followed == null ? shown : Stream.concat(shown.stream().filter(found ->
                found.character().characterId() != followed.character().characterId()), Stream.of(followed)).toList();
    }

    List<String> notes(StarMap map) {
        List<String> notes = new ArrayList<>();
        if (!notAllowed.isEmpty()) {
            notes.add("To see " + String.join(", ", notAllowed) + " here, log in again from File > Characters");
        }
        if (followed != null && notFound) {
            notes.add("Couldn't read where " + followed.character().characterName() + " is - trying again");
        } else if (followed != null && followed.systemId() != null && map.indexOf(followed.systemId()) < 0) {
            notes.add(followed.character().characterName() + " is in a system no stargate leads to, so it isn't on "
                    + "the map");
        }
        return notes;
    }
}
