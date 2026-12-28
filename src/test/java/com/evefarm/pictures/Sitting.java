package com.evefarm.pictures;

import com.evefarm.db.dao.SettingsDao;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

enum Sitting {

    GUIDE(1.5, Scene.OF_THE_GUIDE, Map.of()),
    INTEL(1.5, Scene.OF_INTEL, Map.of(SettingsDao.INTEL_CHANNELS, IntelLogs.CHANNEL)),
    WINDOWS(1.5, List.of(), Map.of(SettingsDao.ALERT_PLAYER_ATTACK, "true", SettingsDao.ALERT_DECLOAK, "true",
            SettingsDao.ALERT_INTEL, "true", SettingsDao.ALERT_DESKTOP, "true", SettingsDao.ALERT_VOICE, "true",
            SettingsDao.UPDATE_AUTO_CHECK, "true")),
    GIF(1.25, Scene.OF_THE_GIF, Map.of()),
    THEMES(1.25, Scene.OF_THE_THEMES, Map.of());

    private static final List<String> WINDOW_NAMES = List.of("characters", "settings", "copy-eve-settings",
            "contract", "alerts", "abyss-run", "update", "show-tabs", "new-pin");

    private final double scale;
    private final List<Scene> scenes;
    private final Map<String, String> settings;

    Sitting(double scale, List<Scene> scenes, Map<String, String> settings) {
        this.scale = scale;
        this.scenes = scenes;
        this.settings = settings;
    }

    double scale() {
        return scale;
    }

    List<Scene> scenes() {
        return scenes;
    }

    List<String> names() {
        return this == WINDOWS ? WINDOW_NAMES : scenes.stream().map(Scene::name).toList();
    }

    Map<String, String> settings() {
        return settings;
    }

    Map<String, Map<String, Integer>> columns() {
        return this != GIF ? Map.of() : Map.of(
                "lpStore", widths("item:262 lpCost:75 iskCost:112 sellPrice:125 dailyVolume:95 iskPerLpSell:88 "
                        + "netIskPerLpSell:105 profitSell:118"),
                "abyss", widths("started:135 tier:118 weather:78 ship:80 time:62 result:82 loot:128 profit:128 "
                        + "iskPerHour:128"),
                "skillPlan", widths("position:34 skill:215 time:105 finish:130 sp:90 attributes:165"),
                "whatToBuild", widths("product:215 tech:60 owner:140 cost:122 profit:118 margin:65 iskPerHour:112 "
                        + "time:80 soldPerDay:85"));
    }

    private static Map<String, Integer> widths(String text) {
        Map<String, Integer> widths = new LinkedHashMap<>();
        for (String column : text.split(" ")) {
            widths.put(column.split(":")[0], Integer.valueOf(column.split(":")[1]));
        }
        return widths;
    }
}
