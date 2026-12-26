package com.evefarm.esi;

import com.evefarm.util.WebService;

import java.time.Duration;

public final class Adam4EveApi {

    private static final String STRUCTURES_URL = "https://static.adam4eve.eu/IDs/playerStructure_IDs.csv";

    private final WebService adam4Eve = new WebService("Adam4EVE", Duration.ofSeconds(20));

    public String fetchStructures() {
        return adam4Eve.get(STRUCTURES_URL).text();
    }
}
