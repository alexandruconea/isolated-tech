package com.evefarm.ui;

import com.evefarm.model.OrePlace;
import com.evefarm.model.OrePlace.Empire;
import com.evefarm.model.OrePlace.Space;

import java.util.List;
import java.util.stream.Collectors;

record OreFound(List<OrePlace> places) implements Comparable<OreFound> {

    List<Space> spaces() {
        return places.stream().map(OrePlace::space).distinct().sorted().toList();
    }

    String mark(Space space) {
        String name = switch (space) {
            case HIGH -> "High";
            case LOW -> "Low";
            case NULL -> "Null";
            case WORMHOLE -> "WH";
            case POCHVEN -> "Pochven";
        };
        String empires = empires(space);
        return empires.isEmpty() ? name : name + " " + empires;
    }

    private String empires(Space space) {
        List<OrePlace> here = places.stream().filter(place -> place.space() == space).toList();
        if (here.stream().anyMatch(place -> place.empires().isEmpty())) {
            return "";
        }
        return here.stream().flatMap(place -> place.empires().stream()).distinct().sorted()
                .map(Empire::letter).map(String::valueOf).collect(Collectors.joining());
    }

    String toolTip() {
        return places.isEmpty() ? null : places.stream().map(OreFound::line).collect(Collectors.joining("\n"));
    }

    private static String line(OrePlace place) {
        return place.details().isEmpty() ? place.space().toString() : place.space() + ": " + place.details();
    }

    @Override
    public int compareTo(OreFound other) {
        return toString().compareTo(other.toString());
    }

    @Override
    public String toString() {
        return places.stream().map(OreFound::line).collect(Collectors.joining(", "));
    }
}
