package com.evefarm.ui;

import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Sizes;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ScrollPaneConstants;
import java.awt.BorderLayout;
import java.awt.Frame;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Consumer;

import static com.evefarm.ui.scale.Scale.px;

final class IntelChannelsDialog extends JDialog {

    private static final int WIDTH = 380;
    private static final int LIST_HEIGHT = 200;

    private final List<JCheckBox> boxes = new ArrayList<>();
    private final JPanel column = new JPanel(new GridLayout(0, 1));
    private final JTextField nameField = new JTextField(18);
    private final Consumer<List<String>> onSaved;

    IntelChannelsDialog(Frame owner, Collection<String> found, Collection<String> chosen,
                        Consumer<List<String>> onSaved) {
        super(owner, "Intel Channels", true);
        this.onSaved = onSaved;
        offered(found, chosen).forEach(channel -> addBox(channel, contains(chosen, channel)));

        JPanel held = new JPanel(new BorderLayout());
        held.add(column, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(held, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        Sizes.prefer(scroll, WIDTH, LIST_HEIGHT);
        Sizes.step(scroll, 16);
        held.setBorder(Borders.empty(4, 8, 4, 8));

        Inputs.hint(nameField, "Another channel, as EVE shows it");
        JButton add = new JButton("Add", FontAwesome.menu("plus"));
        add.addActionListener(e -> addTyped());
        nameField.addActionListener(e -> addTyped());
        JPanel typed = new JPanel(Layouts.border(8, 0));
        typed.add(nameField, BorderLayout.CENTER);
        typed.add(add, BorderLayout.EAST);

        JTextArea note = new JTextArea("Tick the channels your alliance or coalition reports hostiles in. The list "
                + "has the channels found in your chat logs. EVE logs chat only while Log Chat to File is on in its "
                + "settings (Esc), and Isolated Tech reads it only on this computer.");
        TextAreaStyler.informational(note);
        note.setForeground(UiColors.muted());
        Sizes.wrap(note, () -> px(WIDTH));

        JPanel content = new JPanel(Layouts.border(0, Dialogs.MARGIN));
        content.add(note, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(typed, BorderLayout.SOUTH);
        Dialogs.fill(this, content, Dialogs.confirming(this, Dialogs.save(this::save), Dialogs.cancel(this)));
        pack();
        setLocationRelativeTo(owner);
    }

    static List<String> offered(Collection<String> found, Collection<String> chosen) {
        TreeSet<String> offered = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        offered.addAll(chosen);
        offered.addAll(found);
        return List.copyOf(offered);
    }

    private static boolean contains(Collection<String> channels, String channel) {
        return channels.stream().anyMatch(channel::equalsIgnoreCase);
    }

    private void addBox(String channel, boolean ticked) {
        JCheckBox box = new JCheckBox(channel, ticked);
        box.putClientProperty("html.disable", Boolean.TRUE);
        boxes.add(box);
        column.add(box);
    }

    private void addTyped() {
        String name = nameField.getText().strip();
        if (name.isEmpty()) {
            return;
        }
        boxes.stream().filter(box -> box.getText().equalsIgnoreCase(name)).findFirst()
                .ifPresentOrElse(box -> box.setSelected(true), () -> addBox(name, true));
        nameField.setText("");
        column.revalidate();
        column.repaint();
    }

    List<String> chosen() {
        return boxes.stream().filter(JCheckBox::isSelected).map(JCheckBox::getText).toList();
    }

    private void save() {
        addTyped();
        onSaved.accept(chosen());
        dispose();
    }
}
