package com.evefarm.ui.base;

import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class Parts {

    private static final int LONGEST_WAIT_SECONDS = 60;

    public static <T extends Component> List<T> all(Container parent, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            }
            if (child instanceof Container container) {
                found.addAll(all(container, type));
            }
        }
        return found;
    }

    public static AbstractButton button(Container parent, String text) {
        return all(parent, AbstractButton.class).stream().filter(button -> text.equals(button.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("No button says " + text));
    }

    public static void press(Container parent, String text) {
        runInTheWindow(() -> button(parent, text).doClick());
    }

    public static List<String> texts(Container parent) {
        return all(parent, JLabel.class).stream().map(JLabel::getText).filter(Objects::nonNull).toList();
    }

    public static List<String> column(JTable table, String header) {
        int column = columnIndex(table, header);
        return IntStream.range(0, table.getRowCount())
                .mapToObj(row -> String.valueOf(table.getValueAt(row, column))).toList();
    }

    public static int columnIndex(JTable table, String header) {
        return IntStream.range(0, table.getColumnCount())
                .filter(i -> header.equals(table.getColumnName(i))).findFirst()
                .orElseThrow(() -> new AssertionError("No column is called " + header));
    }

    public static void layOut(Container parent) {
        parent.invalidate();
        parent.doLayout();
        for (Component child : parent.getComponents()) {
            if (child instanceof Container container) {
                layOut(container);
            }
        }
    }

    public static void until(BooleanSupplier condition, Supplier<Object> shown) throws Exception {
        Instant deadline = Instant.now().plusSeconds(LONGEST_WAIT_SECONDS);
        boolean[] met = new boolean[1];
        while (!met[0] && Instant.now().isBefore(deadline)) {
            Thread.sleep(2);
            SwingUtilities.invokeAndWait(() -> met[0] = condition.getAsBoolean());
        }
        assertTrue(met[0], () -> String.valueOf(shown.get()));
    }

    private Parts() {
    }
}
