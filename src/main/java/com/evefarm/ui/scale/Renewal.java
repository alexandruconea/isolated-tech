package com.evefarm.ui.scale;

import com.formdev.flatlaf.util.UIScale;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JRootPane;
import javax.swing.JSlider;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.LayoutManager;
import java.awt.Point;
import java.awt.Window;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;

// shows the open app at another scale: every part gets its look again and keeps what was set or typed in it
public final class Renewal {

    private static final String SIZED = "evefarm.sizedAtScale";
    private static final String DIVIDED = "evefarm.dividedAtScale";

    // the size of a window from before the scale changed, with what it needed then, and the one it has since
    private record Sized(Dimension size, Dimension needed, double factor, Dimension shown) {

        private static Sized of(Window window, JRootPane root) {
            Dimension size = window.getSize();
            return root.getClientProperty(SIZED) instanceof Sized known && known.shown.equals(size) ? known
                    : new Sized(size, window.getPreferredSize(), Scale.factor(), size);
        }

        private Dimension grown(Dimension needsNow) {
            double grown = Scale.factor() / factor;
            return grown == 1 ? size : new Dimension(length(size.width, needed.width, needsNow.width, grown),
                    length(size.height, needed.height, needsNow.height, grown));
        }

        private void keep(Window window, JRootPane root) {
            root.putClientProperty(SIZED, new Sized(size, needed, factor, window.getSize()));
        }
    }

    // where the user left a divider, and where it is since the scale changed
    private record Divided(int place, int length, double factor, int shownPlace, int shownLength) {

        private static Divided of(JSplitPane split) {
            int place = split.getDividerLocation();
            int length = Dividers.length(split);
            return split.getClientProperty(DIVIDED) instanceof Divided known && known.shownPlace == place
                    && known.shownLength == length ? known : new Divided(place, length, Scale.factor(), place, length);
        }

        private void place(JSplitPane split) {
            double grown = Scale.factor() / factor;
            split.setDividerLocation(length == 0 ? (int) Math.round(place * grown)
                    : Dividers.moved(place, length, Dividers.length(split), grown, split.getResizeWeight()));
            split.validate();
        }

        private void keep(JSplitPane split) {
            split.putClientProperty(DIVIDED,
                    new Divided(place, length, factor, split.getDividerLocation(), Dividers.length(split)));
        }
    }

    private final Set<Component> parts = new LinkedHashSet<>();
    private final List<DoubleConsumer> looks = new ArrayList<>();
    private final List<Runnable> windows = new ArrayList<>();
    private final List<Runnable> dividers = new ArrayList<>();
    private final List<Runnable> last = new ArrayList<>();

    public static void to(float zoom) {
        if (zoom == UIScale.getZoomFactor()) {
            return;
        }
        MenuSelectionManager.defaultManager().clearSelectedPath();
        double before = Scale.factor();
        Renewal renewal = new Renewal();
        UIScale.setZoomFactor(zoom);
        renewal.run(Scale.factor() / before);
    }

    private Renewal() {
        Stream.of(Window.getWindows()).forEach(this::add);
        Followers.rootsOutsideWindows().forEach(this::add);
    }

    private void add(Component part) {
        if (part == null || !parts.add(part)) {
            return;
        }
        if (part instanceof JComponent own) {
            rememberLook(own);
            add(own.getComponentPopupMenu());
        }
        switch (part) {
            case JDialog dialog -> remember(dialog, dialog.getRootPane());
            case JFrame frame -> remember(frame, frame.getRootPane());
            case JMenu menu -> add(menu.getPopupMenu());
            case JSplitPane split -> remember(split);
            case JViewport view -> remember(view);
            case JTextField line -> {
                int side = line.getHorizontalAlignment();
                looks.add(grown -> line.setHorizontalAlignment(side));
            }
            case JTextArea area -> remember(area);
            case JTable table -> {
                stopEditing(table);
                Dimension between = table.getIntercellSpacing();
                looks.add(grown -> table.setIntercellSpacing(between));
            }
            case JList<?> list -> {
                addRenderer(list.getCellRenderer());
                LayoutManager layout = list.getLayout();
                looks.add(grown -> list.setLayout(layout));
            }
            case JComboBox<?> combo -> {
                addRenderer(combo.getRenderer());
                remember(combo);
            }
            default -> {
            }
        }
        if (part instanceof Container container) {
            if (container.getLayout() instanceof Layouts.Flow) {
                rememberRoom(container);
            }
            Stream.of(container.getComponents()).forEach(this::add);
        }
    }

    private void addRenderer(Object renderer) {
        if (renderer instanceof Component part) {
            add(part);
        }
    }

    // the look puts its own colors and borders back where others, or none, were chosen
    private void rememberLook(JComponent part) {
        if (part instanceof DefaultTableCellRenderer) {
            return;
        }
        Color ink = part.getForeground();
        Color ground = part.getBackground();
        Border border = part.getBorder();
        looks.add(grown -> {
            if (!Objects.equals(part.getForeground(), ink)) {
                part.setForeground(ink);
            }
            if (!Objects.equals(part.getBackground(), ground)) {
                part.setBackground(ground);
            }
            if (part.getBorder() != border) {
                part.setBorder(border);
            }
        });
    }

    private void remember(JDialog dialog, JRootPane root) {
        Sized sized = Sized.of(dialog, root);
        windows.add(() -> Screens.resize(dialog, sized.grown(dialog.getPreferredSize())));
        last.add(() -> sized.keep(dialog, root));
    }

    // the main window keeps the room it has, unless what is in it needs more
    private void remember(JFrame frame, JRootPane root) {
        if (frame.getExtendedState() == Frame.NORMAL) {
            Sized sized = Sized.of(frame, root);
            windows.add(() -> {
                Dimension least = frame.getMinimumSize();
                Screens.resize(frame, new Dimension(Math.max(sized.size().width, least.width),
                        Math.max(sized.size().height, least.height)));
            });
            last.add(() -> sized.keep(frame, root));
        }
    }

    // a window that is just as large as what is in it stays so, any other grows with it
    static int length(int was, int needed, int needsNow, double grown) {
        int asMuch = (int) Math.round(was * grown);
        return was == needed ? needsNow : was > needed ? Math.max(asMuch, needsNow) : asMuch;
    }

    private void remember(JSplitPane split) {
        Divided divided = Divided.of(split);
        if (divided.place() > 0) {
            dividers.add(() -> divided.place(split));
            last.add(() -> divided.keep(split));
        }
    }

    private void remember(JViewport port) {
        Point place = port.getViewPosition();
        Dimension size = port.getViewSize();
        if (place.x > 0 || place.y > 0) {
            last.add(() -> {
                Dimension now = port.getViewSize();
                port.setViewPosition(new Point(moved(place.x, size.width, now.width, port.getWidth()),
                        moved(place.y, size.height, now.height, port.getHeight())));
            });
        }
    }

    static int moved(int place, int length, int newLength, int shown) {
        long at = length == 0 ? 0 : Math.round((double) place * newLength / length);
        return Math.clamp(at, 0, Math.max(0, newLength - shown));
    }

    private void remember(JTextArea area) {
        List<Component> inside = List.of(area.getComponents());
        looks.add(grown -> inside.forEach(area::add));
        rememberRoom(area);
    }

    // a text or a row of buttons that wraps asks for as much room as it has
    private void rememberRoom(Component part) {
        Dimension size = part.getSize();
        looks.add(grown -> part.setSize((int) Math.round(size.width * grown), (int) Math.round(size.height * grown)));
    }

    private void remember(JComboBox<?> combo) {
        if (combo.isEditable()) {
            Object typed = combo.getEditor().getItem();
            looks.add(grown -> combo.getEditor().setItem(typed));
        }
    }

    private static void stopEditing(JTable table) {
        if (table.isEditing() && !table.getCellEditor().stopCellEditing()) {
            table.getCellEditor().cancelCellEditing();
        }
    }

    private void run(double grown) {
        for (Component part : parts) {
            if (part instanceof JComponent own) {
                own.updateUI();
            }
            // the first time it still measured its own labels as they were
            if (part instanceof JSlider slider) {
                slider.updateUI();
            }
        }
        looks.forEach(look -> look.accept(grown));
        Followers.tell(grown);
        measureAgain();
        // what was measured before its parts had their new size
        Followers.tell(1);
        measureAgain();
        windows.forEach(Runnable::run);
        validate();
        // rows that wrap know their height only once they have their width
        measureAgain();
        validate();
        dividers.forEach(Runnable::run);
        validate();
        last.forEach(Runnable::run);
        // a text scrolls to its cursor a little later, and a window may fit itself to what is in it
        SwingUtilities.invokeLater(() -> last.forEach(Runnable::run));
    }

    private void measureAgain() {
        parts.forEach(Component::invalidate);
    }

    private static void validate() {
        for (Window window : Window.getWindows()) {
            window.validate();
            window.repaint();
        }
    }
}
