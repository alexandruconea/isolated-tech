package com.evefarm.esi;

import com.evefarm.model.Wormhole;
import com.evefarm.model.Wormhole.Size;
import com.evefarm.util.DateUtil;
import com.evefarm.util.Json;
import com.evefarm.util.WebService;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;

public final class ScoutApi {

    private static final Logger LOG = Logger.getLogger(ScoutApi.class.getName());
    private static final String URL = "https://api.eve-scout.com/v2/public/signatures";

    private final WebService scout = new WebService("EvE-Scout");

    public List<Wormhole> wormholes() {
        return parse(scout.get(URL).text());
    }

    static List<Wormhole> parse(String json) {
        JsonNode all = Json.tree(json, "the wormholes from EvE-Scout");
        if (!all.isArray()) {
            throw new IllegalStateException("EvE-Scout sent something else than a list");
        }
        List<Wormhole> found = new ArrayList<>();
        int unreadable = 0;
        for (JsonNode hole : all) {
            if (hole.path("signature_type").asText().equals("wormhole") && hole.path("completed").asBoolean()) {
                Instant closesAt = DateUtil.parseInstant(hole.path("expires_at").asText()).orElse(null);
                if (closesAt == null) {
                    unreadable++;
                    continue;
                }
                found.add(new Wormhole(hole.path("out_system_id").asLong(), hole.path("out_system_name").asText(),
                        hole.path("out_signature").asText(), hole.path("in_system_id").asLong(),
                        hole.path("in_signature").asText(), size(hole.path("max_ship_size").asText()), closesAt));
            }
        }
        if (unreadable > 0) {
            LOG.warning("Left out " + unreadable + " of " + all.size() + " signatures from EvE-Scout: "
                    + "the time when the wormhole closes couldn't be read");
        }
        return found;
    }

    private static Size size(String name) {
        return Arrays.stream(Size.values()).filter(size -> size.name().equals(name.toUpperCase(Locale.ROOT)))
                .findFirst().orElse(Size.UNKNOWN);
    }
}
