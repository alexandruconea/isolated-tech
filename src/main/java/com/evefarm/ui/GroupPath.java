package com.evefarm.ui;

import com.evefarm.model.MarketTree.Group;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.UiColors;

import javax.swing.JLabel;
import java.awt.FontMetrics;
import java.awt.Point;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

final class GroupPath extends JLabel {

    private static final String THEN = " > ";

    private transient List<Group> groups = List.of();

    GroupPath(Consumer<Group> open) {
        super(" ");
        putClientProperty("html.disable", Boolean.TRUE);
        setForeground(UiColors.muted());
        Clicks.onLinks(this, this::groupAt, group -> "Show everything in " + group.name(), open);
    }

    void show(List<Group> newGroups) {
        groups = newGroups;
        setText(newGroups.isEmpty() ? " " : text(newGroups));
    }

    static String text(List<Group> groups) {
        return groups.stream().map(Group::name).collect(Collectors.joining(THEN));
    }

    private Group groupAt(Point point) {
        FontMetrics metrics = getFontMetrics(getFont());
        int left = getInsets().left;
        for (Group group : groups) {
            int right = left + metrics.stringWidth(group.name());
            if (point.x >= left && point.x < right) {
                return group;
            }
            left = right + metrics.stringWidth(THEN);
        }
        return null;
    }
}
