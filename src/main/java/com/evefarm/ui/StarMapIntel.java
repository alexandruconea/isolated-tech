package com.evefarm.ui;

import com.evefarm.model.StarMap;
import com.evefarm.service.IntelService;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

final class StarMapIntel {

    private IntelService service;
    private StarMapIntelPane pane;
    private Map<Long, IntelService.Report> hostiles = Map.of();

    StarMapIntelPane read(IntelService newService, Consumer<int[]> onChosen) {
        service = newService;
        pane = new StarMapIntelPane(service, onChosen);
        return pane;
    }

    boolean show(StarMap map, StarMapView view) {
        if (service == null) {
            return false;
        }
        Map<Long, IntelService.Report> before = hostiles;
        hostiles = service.hostiles();
        Instant now = Instant.now();
        Map<Integer, Double> rings = new HashMap<>();
        hostiles.forEach((id, report) -> {
            int system = map.indexOf(id);
            if (system >= 0) {
                rings.put(system, StarMapIntelPane.strength(report.at(), now));
            }
        });
        view.showHostiles(rings);
        pane.refresh(map);
        return !before.keySet().equals(hostiles.keySet());
    }

    IntelService.Report hostileIn(long system) {
        return hostiles.get(system);
    }

    Set<Integer> systems(StarMap map) {
        return hostiles.keySet().stream().map(map::indexOf).filter(system -> system >= 0)
                .collect(Collectors.toSet());
    }

    int range() {
        return service == null ? IntelService.DEFAULT_ALERT_JUMPS : service.alertJumps();
    }
}
