package com.evefarm.ui.scale;

import javax.swing.JComponent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.DoubleConsumer;

final class Followers {

    private static final String CHANGES = "evefarm.scaleChanges";
    static final Map<JComponent, Long> NUMBERS = new WeakHashMap<>();
    private static long last;

    static void add(JComponent part, String what, DoubleConsumer change) {
        add(part).put(what, change);
    }

    @SuppressWarnings("unchecked")
    static Map<String, DoubleConsumer> add(JComponent part) {
        if (part.getClientProperty(CHANGES) instanceof Map<?, ?> changes) {
            return (Map<String, DoubleConsumer>) changes;
        }
        Map<String, DoubleConsumer> changes = new LinkedHashMap<>();
        part.putClientProperty(CHANGES, changes);
        synchronized (NUMBERS) {
            NUMBERS.put(part, last++);
        }
        return changes;
    }

    static Set<Component> rootsOutsideWindows() {
        Set<Component> roots = new LinkedHashSet<>();
        for (JComponent part : inOrder()) {
            Component root = part;
            for (Container parent = part.getParent(); parent != null; parent = parent.getParent()) {
                root = parent;
            }
            if (!(root instanceof Window)) {
                roots.add(root);
            }
        }
        return roots;
    }

    static void tell(double grown) {
        for (JComponent part : inOrder()) {
            List.copyOf(add(part).values()).forEach(change -> change.accept(grown));
        }
    }

    private static List<JComponent> inOrder() {
        synchronized (NUMBERS) {
            return NUMBERS.entrySet().stream().sorted(Map.Entry.comparingByValue()).map(Map.Entry::getKey).toList();
        }
    }

    private Followers() {
    }
}
