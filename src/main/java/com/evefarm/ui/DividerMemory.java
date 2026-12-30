package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.scale.Dividers;
import com.evefarm.ui.scale.Scale;

import javax.swing.JSplitPane;
import javax.swing.Timer;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

import static com.evefarm.ui.scale.Scale.px;

final class DividerMemory {

    private static final String LENGTH = "_length";
    private static final int SAVE_DELAY_MILLIS = 500;

    static void install(JSplitPane split, SettingsDao settings, String key, double defaultLocation) {
        int saved = settings.getInt(key, 0);
        if (saved > 0) {
            split.setDividerLocation(Scale.shown(saved));
            onceShown(split, () -> fit(split, settings, key));
        } else if (defaultLocation >= 1) {
            split.setDividerLocation(px((int) defaultLocation));
        } else {
            onceShown(split, () -> split.setDividerLocation(defaultLocation));
        }
        Timer saver = new Timer(SAVE_DELAY_MILLIS, e -> {
            settings.set(key, String.valueOf(Scale.kept(split.getDividerLocation())));
            settings.set(key + LENGTH, String.valueOf(Scale.kept(Dividers.length(split))));
        });
        saver.setRepeats(false);
        split.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, e -> {
            if (split.getWidth() > 0) {
                saver.restart();
            }
        });
    }

    private static void onceShown(JSplitPane split, Runnable action) {
        split.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (Dividers.length(split) > 0) {
                    split.removeComponentListener(this);
                    action.run();
                }
            }
        });
    }

    // the window, or everything in it, may have had another size when the place was saved
    private static void fit(JSplitPane split, SettingsDao settings, String key) {
        int length = Dividers.length(split);
        int before = Scale.shown(settings.getInt(key + LENGTH, length));
        if (Math.abs(before - length) > 1) {
            split.setDividerLocation(Dividers.moved(Scale.shown(settings.getInt(key, 0)), before, length, 1,
                    split.getResizeWeight()));
        }
    }

    private DividerMemory() {
    }
}
