package com.evefarm.pictures;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatTextFieldUI;

import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JRadioButton;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JViewport;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.text.JTextComponent;
import java.awt.Component;
import java.awt.Container;
import java.awt.Insets;
import java.awt.Rectangle;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

final class CutTexts {

    private static final int LEAST_VISIBLE = 12;
    private static final int HARDLY_CUT = 3;

    private final List<String> found = new ArrayList<>();

    static List<String> in(Container shown) {
        CutTexts texts = new CutTexts();
        texts.look(shown);
        return texts.found;
    }

    private void look(Component part) {
        if (!part.isVisible() || part instanceof JViewport || part instanceof JTable) {
            if (part instanceof JViewport viewport && viewport.getView() instanceof JTable table) {
                lookAtNumbers(table);
            }
            return;
        }
        if (part instanceof AbstractButton button) {
            Icon icon = button instanceof JCheckBox ? UIManager.getIcon("CheckBox.icon")
                    : button instanceof JRadioButton ? UIManager.getIcon("RadioButton.icon") : button.getIcon();
            compare(button, button.getText(), icon, button.getIconTextGap());
        } else if (part instanceof JLabel label && label.getIcon() != null) {
            compare(label, label.getText(), label.getIcon(), label.getIconTextGap());
        } else if (part instanceof JTextField field && field.getText().isEmpty()
                && field.getUI() instanceof FlatTextFieldUI look
                && field.getClientProperty(FlatClientProperties.PLACEHOLDER_TEXT) instanceof String hint) {
            compare("hint \"" + hint + "\"", field.getFontMetrics(field.getFont()).stringWidth(hint), roomIn(look));
        }
        if (part.isShowing() && part instanceof JComponent holder && (part instanceof JLabel
                || part instanceof AbstractButton || part instanceof JComboBox || part instanceof JTextComponent)) {
            Rectangle seen = holder.getVisibleRect();
            if (seen.height < part.getHeight() - HARDLY_CUT || seen.width < Math.min(part.getWidth(), LEAST_VISIBLE)) {
                found.add(part.getClass().getSimpleName() + " at " + part.getX() + "," + part.getY() + " of "
                        + part.getParent().getClass().getSimpleName() + " shows only " + seen.width + "x" + seen.height
                        + " of " + part.getWidth() + "x" + part.getHeight());
            }
        }
        if (part instanceof Container container) {
            for (Component child : container.getComponents()) {
                look(child);
            }
        }
    }

    private void lookAtNumbers(JTable table) {
        Rectangle seen = table.getVisibleRect();
        for (int row = 0; row < table.getRowCount(); row++) {
            for (int column = 0; column < table.getColumnCount(); column++) {
                Rectangle cell = table.getCellRect(row, column, false);
                if (seen.contains(cell) && table.prepareRenderer(table.getCellRenderer(row, column), row, column)
                        instanceof JLabel number && number.getHorizontalAlignment() == SwingConstants.RIGHT) {
                    compare("\"" + number.getText() + "\" under " + table.getColumnName(column),
                            number.getPreferredSize().width, cell.width);
                }
            }
        }
    }

    private void compare(JComponent part, String text, Icon icon, int gap) {
        if (text != null && !text.isBlank() && !text.startsWith("<html") && !text.contains("\n")
                && part.getWidth() > 0) {
            Insets around = part.getInsets();
            compare(part.getClass().getSimpleName() + " \"" + text + "\"", around.left + around.right
                    + part.getFontMetrics(part.getFont()).stringWidth(text)
                    + (icon == null ? 0 : icon.getIconWidth() + gap), part.getWidth());
        }
    }

    private void compare(String what, int needed, int given) {
        if (needed > given) {
            found.add(what + " needs " + needed + " pixels and has " + given);
        }
    }

    private static int roomIn(FlatTextFieldUI look) {
        try {
            Method room = FlatTextFieldUI.class.getDeclaredMethod("getVisibleEditorRect");
            room.setAccessible(true);
            return room.invoke(look) instanceof Rectangle place ? place.width : Integer.MAX_VALUE;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("FlatLaf no longer tells where a text field shows its text", e);
        }
    }

    private CutTexts() {
    }
}
