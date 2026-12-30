package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Fonts;
import com.evefarm.ui.scale.Layouts;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

final class PasteBox extends JPanel {

    private static final Logger LOG = Logger.getLogger(PasteBox.class.getName());
    private static final int TYPING_PAUSE_MILLIS = 350;
    private static final int UNKNOWN_SHOWN = 3;

    private final JTextArea area = new JTextArea();
    private final JLabel unknown = new ClippedLabel();

    PasteBox(SettingsDao settings, String key, String title, String hint, Consumer<String> onChanged,
             JButton... more) {
        super(Layouts.border(0, 6));
        area.setText(settings.getOrDefault(key, ""));
        area.setMargin(new Insets(6, 8, 6, 8));
        Fonts.ofLabels(area);
        EmptyHint.in(area, hint);
        Timer pause = new Timer(TYPING_PAUSE_MILLIS, e -> {
            settings.set(key, area.getText());
            onChanged.accept(area.getText());
        });
        pause.setRepeats(false);
        area.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                pause.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                pause.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                pause.restart();
            }
        });

        JButton paste = new JButton("Paste", Icons.CLIPBOARD);
        paste.setToolTipText("Replace the list with what you copied, from an inventory window in EVE or from anywhere");
        paste.addActionListener(e -> paste(Toolkit.getDefaultToolkit().getSystemClipboard()));
        JButton clear = new JButton("Clear", Icons.CLEAR);
        clear.setToolTipText("Empty the list");
        clear.addActionListener(e -> area.setText(""));
        JPanel buttons = new JPanel(new WrapFlowLayout(6, 4));
        buttons.add(paste);
        for (JButton button : more) {
            buttons.add(button);
        }
        buttons.add(clear);
        JPanel top = new JPanel(Layouts.border(0, 4));
        top.add(Titles.section(title), BorderLayout.NORTH);
        top.add(buttons, BorderLayout.CENTER);
        unknown.setForeground(UiColors.warning());
        unknown.setVisible(false);
        setBorder(Borders.empty(8, 8, 8, 4));
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(area), BorderLayout.CENTER);
        add(unknown, BorderLayout.SOUTH);
    }

    String text() {
        return area.getText();
    }

    void setText(String text) {
        area.setText(text);
        area.setCaretPosition(0);
    }

    void showUnknown(List<String> names) {
        unknown.setText(describeUnknown(names));
        unknown.setToolTipText(names.isEmpty() ? null : "Not known:\n" + String.join("\n", names));
        unknown.setVisible(!names.isEmpty());
    }

    static String describeUnknown(List<String> names) {
        if (names.isEmpty()) {
            return " ";
        }
        String shown = String.join(", ", names.subList(0, Math.min(UNKNOWN_SHOWN, names.size())));
        return "Left out: " + shown + (names.size() <= UNKNOWN_SHOWN ? ""
                : " and " + (names.size() - UNKNOWN_SHOWN) + " more");
    }

    void paste(Clipboard clipboard) {
        try {
            if (clipboard.getData(DataFlavor.stringFlavor) instanceof String text) {
                setText(text);
            }
        } catch (UnsupportedFlavorException e) {
            warn("What you copied isn't text.");
        } catch (IOException | IllegalStateException e) {
            LOG.log(Level.WARNING, "Couldn't read the clipboard", e);
            warn("Couldn't read what you copied. Try again.");
        }
    }

    private void warn(String problem) {
        unknown.setText(problem);
        unknown.setToolTipText(null);
        unknown.setVisible(true);
    }
}
