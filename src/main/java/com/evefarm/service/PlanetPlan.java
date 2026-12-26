package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetSystem;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

public record PlanetPlan(int typeId, double perHour, List<Colony> colonies, Map<Integer, Double> needs,
                         Map<Integer, Double> bought, Set<Integer> notHere, int extraColonists, Money money,
                         Haul haul) {

    public static final double HOURS_PER_DAY = 24;
    public static final int MOST_COLONIES = 6;

    public record Colonist(Long characterId, String name, CommandCenter commandCenter, int customsCode,
                           int freeColonies, Set<Planet> taken) {

        static List<Colonist> extra(int count) {
            return IntStream.rangeClosed(1, count).mapToObj(number -> new Colonist(null, "New character " + number,
                    CommandCenter.LEVEL_5, 0, MOST_COLONIES, Set.of())).toList();
        }

        public boolean isExtra() {
            return characterId == null;
        }
    }

    public record Colony(Colonist colonist, PlanetSystem system, Planet planet, ColonyDesign design) {

        public String name() {
            return system.nameOf(planet);
        }

        public boolean isFactory() {
            return design.jobs().stream().anyMatch(job -> job.work().extracted().isEmpty());
        }
    }

    public record Money(Double sales, Double purchases, double customs, double setup) {

        public Double profit() {
            return sales == null || purchases == null ? null : sales - purchases - customs;
        }
    }

    public record Haul(double volumePerDay, int systems, int jumps) {
    }

    public boolean isPossible() {
        return perHour > 0;
    }

    public double perDay() {
        return perHour * HOURS_PER_DAY;
    }

    public long factoryColonies() {
        return colonies.stream().filter(Colony::isFactory).count();
    }
}
