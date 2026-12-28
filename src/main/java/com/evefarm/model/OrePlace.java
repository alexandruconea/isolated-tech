package com.evefarm.model;

import java.util.List;
import java.util.stream.Collectors;

public record OrePlace(Space space, String near, String site) {

    public enum Space {
        HIGH("High-sec"),
        LOW("Low-sec"),
        NULL("Null-sec"),
        WORMHOLE("Wormholes"),
        POCHVEN("Pochven");

        private final String label;

        Space(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum Empire {
        AMARR("Amarr"),
        CALDARI("Caldari"),
        GALLENTE("Gallente"),
        MINMATAR("Minmatar");

        private final String label;

        Empire(String label) {
            this.label = label;
        }

        public char letter() {
            return label.charAt(0);
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public OrePlace {
        near = near == null ? "" : near;
        site = site == null ? "" : site;
    }

    public boolean isNear(Empire empire) {
        return near.isEmpty() || near.indexOf(empire.letter()) >= 0;
    }

    public List<Empire> empires() {
        return near.isEmpty() ? List.of() : List.of(Empire.values()).stream().filter(this::isNear).toList();
    }

    public String details() {
        String empires = empires().stream().map(Empire::toString).collect(Collectors.joining(", "));
        return empires.isEmpty() || site.isEmpty() ? empires + site : empires + " - " + site;
    }
}
