package com.evefarm.pictures;

import com.evefarm.ui.base.Parts;

import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JRootPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.text.JTextComponent;
import java.awt.Component;
import java.awt.Rectangle;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import static com.evefarm.ui.scale.Scale.px;
import static com.evefarm.util.Elsewhere.runInTheWindow;

final class Hands {

    private final JRootPane shown;
    private final String scene;

    Hands(JRootPane shown, String scene) {
        this.shown = shown;
        this.scene = scene;
    }

    Hands press(String text) {
        return use(AbstractButton.class, 1, text, button -> button.isEnabled() && (text.equals(button.getText())
                || text.equals(button.getToolTipText())
                || text.equals(button.getAccessibleContext().getAccessibleName())), button -> button.doClick(0));
    }

    Hands choose(String item) {
        return choose(item, 1);
    }

    Hands choose(String item, int nth) {
        return use(JComboBox.class, nth, item, box -> box.isEnabled() && place(box, item) >= 0,
                box -> box.setSelectedIndex(place(box, item)));
    }

    Hands tab(String title) {
        return use(JTabbedPane.class, 1, title, tabs -> tabs.indexOfTab(title) >= 0,
                tabs -> tabs.setSelectedIndex(tabs.indexOfTab(title)));
    }

    Hands type(String hint, String text) {
        return use(JTextField.class, 1, hint,
                field -> String.valueOf(field.getClientProperty("JTextField.placeholderText")).startsWith(hint),
                field -> write(field, text));
    }

    Hands type(int nth, String text) {
        return use(JTextComponent.class, nth, text, JTextComponent::isEditable, field -> write(field, text));
    }

    Hands pick(String item) {
        return use(JList.class, 1, item, list -> place(list, item) >= 0, list -> {
            int place = place(list, item);
            list.ensureIndexIsVisible(place);
            click(list, list.getCellBounds(place, place), 1);
        });
    }

    Hands row(int nth, int row) {
        return use(JTable.class, nth, "row " + row, table -> table.getRowCount() > row,
                table -> click(table, table.getCellRect(row, 0, true), 1));
    }

    Hands open(String cell) {
        return use(JTable.class, 1, cell, table -> rowOf(table, cell) >= 0, table -> {
            Rectangle place = table.getCellRect(rowOf(table, cell), 0, true);
            click(table, place, 1);
            click(table, place, 2);
        });
    }

    Hands mostFirst(String column) {
        return use(JTable.class, 1, column, table -> IntStream.range(0, table.getColumnCount())
                .anyMatch(i -> column.equals(table.getColumnName(i))), table -> {
            int sorted = table.convertColumnIndexToModel(Parts.columnIndex(table, column));
            table.getRowSorter().toggleSortOrder(sorted);
            table.getRowSorter().toggleSortOrder(sorted);
        });
    }

    Hands divide(int nth, int place) {
        return use(JSplitPane.class, nth, "divider", split -> true, split -> split.setDividerLocation(px(place)));
    }

    private <T extends JComponent> Hands use(Class<T> type, int nth, String what, Predicate<T> wanted,
                                             Consumer<T> action) {
        runInTheWindow(() -> {
            List<T> found = Parts.all(shown, type).stream().filter(Component::isShowing).filter(wanted).toList();
            if (found.size() < nth) {
                Workshop.problem(scene + " has no " + type.getSimpleName() + " with " + what);
            } else {
                action.accept(found.get(nth - 1));
            }
        });
        Camera.picture(shown, scene);
        return this;
    }

    private static void write(JTextComponent field, String text) {
        field.setText(text);
        if (field instanceof JTextField line) {
            line.postActionEvent();
        }
    }

    private static int place(JComboBox<?> box, String item) {
        return IntStream.range(0, box.getItemCount()).filter(i -> item.equals(textOf(box, i))).findFirst().orElse(-1);
    }

    private static <T> String textOf(JComboBox<T> box, int place) {
        T item = box.getItemAt(place);
        ListCellRenderer<? super T> renderer = box.getRenderer();
        Component cell = renderer.getListCellRendererComponent(new JList<>(), item, place, false, false);
        return cell instanceof JLabel label && label.getText() != null ? label.getText() : Objects.toString(item);
    }

    private static int place(JList<?> list, String item) {
        return IntStream.range(0, list.getModel().getSize())
                .filter(i -> item.equals(String.valueOf(list.getModel().getElementAt(i)))).findFirst().orElse(-1);
    }

    private static int rowOf(JTable table, String cell) {
        return IntStream.range(0, table.getRowCount()).filter(row -> IntStream.range(0, table.getColumnCount())
                .anyMatch(column -> cell.equals(String.valueOf(table.getValueAt(row, column))))).findFirst().orElse(-1);
    }

    private static void click(JComponent component, Rectangle place, int clicks) {
        int x = place.x + Math.min(60, place.width / 2);
        int y = place.y + place.height / 2;
        for (int id : new int[] {MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED, MouseEvent.MOUSE_CLICKED}) {
            component.dispatchEvent(new MouseEvent(component, id, System.currentTimeMillis(),
                    id == MouseEvent.MOUSE_PRESSED ? InputEvent.BUTTON1_DOWN_MASK : 0, x, y, clicks, false,
                    MouseEvent.BUTTON1));
        }
    }
}
