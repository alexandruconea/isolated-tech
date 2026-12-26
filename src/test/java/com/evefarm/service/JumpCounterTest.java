package com.evefarm.service;

import com.evefarm.model.StarMap;
import com.evefarm.model.StarSystem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;

import static com.evefarm.model.StarMapFixture.AMARR;
import static com.evefarm.model.StarMapFixture.HOME_IN_DELVE;
import static com.evefarm.model.StarMapFixture.JITA;
import static com.evefarm.model.StarMapFixture.PERIMETER;
import static com.evefarm.model.StarMapFixture.newEden;
import static org.junit.jupiter.api.Assertions.assertEquals;

class JumpCounterTest {

    private static final long THERA = 31_000_005L;

    @Test
    void jumpsAreCountedOnTheSavedMap() {
        assertEquals(Map.of(JITA, 0, PERIMETER, 1, AMARR, 3),
                new JumpCounter(() -> newEden()).toSystem(Set.of(JITA, PERIMETER, AMARR, HOME_IN_DELVE, THERA), JITA));
    }

    @Test
    void nobodyFliesThroughZarzakh() {
        List<StarSystem> systems = LongStream.of(1, RoutePlanner.ZARZAKH, 3, 4, 5).mapToObj(id -> new StarSystem(id,
                "System " + id, 0.2, 1, "Constellation", 1, "Region", id, 0, id, 0, 0)).toList();
        StarMap map = new StarMap(systems, List.of(new StarMap.Gate(1, RoutePlanner.ZARZAKH),
                new StarMap.Gate(RoutePlanner.ZARZAKH, 5), new StarMap.Gate(1, 3), new StarMap.Gate(3, 4),
                new StarMap.Gate(4, 5)), List.of());
        JumpCounter counter = new JumpCounter(() -> map);

        assertEquals(Map.of(5L, 3, RoutePlanner.ZARZAKH, 1), counter.toSystem(Set.of(5L, RoutePlanner.ZARZAKH), 1));
        assertEquals(Map.of(1L, 1), counter.toSystem(Set.of(1L), RoutePlanner.ZARZAKH));
    }

    @Test
    void withoutAMapNothingIsCounted() {
        assertEquals(Map.of(), new JumpCounter(() -> new StarMap(List.of(), List.of(), List.of()))
                .toSystem(Set.of(PERIMETER), JITA));
        assertEquals(Map.of(), new JumpCounter(() -> {
            throw new IllegalStateException("offline");
        }).toSystem(Set.of(PERIMETER), JITA));
    }
}
