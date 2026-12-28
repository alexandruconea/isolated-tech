package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarSystem;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Window;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class StarMapPins {

    enum Tone {
        RED("Red", StarMapColors.RED),
        ORANGE("Orange", StarMapColors.ORANGE),
        YELLOW("Yellow", StarMapColors.YELLOW),
        GREEN("Green", StarMapColors.GREEN),
        AQUA("Aqua", StarMapColors.AQUA),
        BLUE("Blue", StarMapColors.BLUE),
        VIOLET("Violet", StarMapColors.VIOLET),
        PINK("Pink", StarMapColors.PINK);

        private final String label;
        private final int hue;

        Tone(String label, int hue) {
            this.label = label;
            this.hue = hue;
        }

        PinMark mark(StarMapColors colors) {
            return new PinMark(colors.hue(hue), colors.background());
        }

        @Override
        public String toString() {
            return label;
        }
    }

    record Pin(long system, Tone tone, String note) {

        Pin {
            tone = tone == null ? Tone.RED : tone;
            note = note == null ? "" : note.strip();
        }
    }

    private final Component near;
    private final SettingsDao settingsDao;
    private final Runnable changed;
    private final LinkedHashMap<Long, Pin> pins = new LinkedHashMap<>();

    StarMapPins(Component near, SettingsDao settingsDao, Runnable changed) {
        this.near = near;
        this.settingsDao = settingsDao;
        this.changed = changed;
        settingsDao.getList(SettingsDao.STAR_MAP_PINS, Pin[].class).orElse(List.of())
                .forEach(pin -> pins.put(pin.system(), pin));
    }

    boolean isPinned(long system) {
        return pins.containsKey(system);
    }

    String noteOn(long system) {
        return isPinned(system) ? pins.get(system).note() : "";
    }

    int count() {
        return pins.size();
    }

    Map<Integer, Pin> on(StarMap map) {
        Map<Integer, Pin> shown = new LinkedHashMap<>();
        pins.forEach((system, pin) -> {
            int index = map.indexOf(system);
            if (index >= 0) {
                shown.put(index, pin);
            }
        });
        return shown;
    }

    void ask(StarSystem system) {
        Window window = SwingUtilities.getWindowAncestor(near);
        Pin pin = pins.get(system.id());
        StarMapPinDialog dialog = pin == null
                ? StarMapPinDialog.forNew(window, system.name(), new Pin(system.id(), usualTone(), ""), this::put)
                : StarMapPinDialog.forChange(window, system.name(), pin, this::put, () -> remove(system.id()));
        dialog.setVisible(true);
    }

    private Tone usualTone() {
        return pins.isEmpty() ? Tone.RED : pins.lastEntry().getValue().tone();
    }

    void put(Pin pin) {
        pins.put(pin.system(), pin);
        save();
    }

    void remove(long system) {
        pins.remove(system);
        save();
    }

    void clear() {
        pins.clear();
        save();
    }

    private void save() {
        settingsDao.setJson(SettingsDao.STAR_MAP_PINS, pins.values());
        changed.run();
    }
}
