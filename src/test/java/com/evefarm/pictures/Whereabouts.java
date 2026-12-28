package com.evefarm.pictures;

import com.evefarm.pictures.account.Pilot;
import com.evefarm.util.CsvTable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Whereabouts {

    private static final Pattern ASKED = Pattern.compile("/characters/(9\\d{7})/location/");

    private final Map<Long, Integer> systems = new HashMap<>();

    Whereabouts(PublicFiles files) {
        CsvTable map = files.csv("mapSolarSystems.csv");
        for (List<String> system : map.rows()) {
            for (Pilot pilot : Pilot.values()) {
                if (pilot.system().equals(map.text(system, "solarSystemName"))) {
                    systems.put(pilot.id(), map.integer(system, "solarSystemID"));
                }
            }
        }
    }

    Optional<String> of(String path) {
        Matcher asked = ASKED.matcher(path);
        return asked.matches() ? Optional.of("{\"solar_system_id\": " + systems.get(Long.valueOf(asked.group(1))) + "}")
                : Optional.empty();
    }
}
