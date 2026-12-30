package com.evefarm.ui;

import com.evefarm.ui.StarMapPins.Pin;
import com.evefarm.ui.StarMapPins.Tone;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.scale.Layouts;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.Window;
import java.util.function.Consumer;

final class StarMapPinDialog extends JDialog {

    static final int LONGEST_NOTE = 60;
    private static final int COLUMNS = 26;

    private final JTextField noteField = new JTextField(COLUMNS);
    private final long system;
    private transient Tone tone;

    private StarMapPinDialog(Window owner, String title, String name, Pin pin, Consumer<Pin> onSave,
                             Runnable onRemove) {
        super(owner, title, ModalityType.APPLICATION_MODAL);
        system = pin.system();
        tone = pin.tone();
        noteField.setText(pin.note());
        Inputs.hint(noteField, "For example: staging");
        Inputs.check(noteField, StarMapPinDialog::fits);
        noteField.setToolTipText("What you want to remember about it. It stands next to the pin on the map");

        JLabel heading = Titles.headline(new JLabel(name));
        heading.putClientProperty("html.disable", Boolean.TRUE);
        JPanel form = new JPanel(Layouts.gridBag());
        place(form, heading, 0, 0);
        place(form, new JLabel("Note:"), 0, 1);
        place(form, noteField, 1, 1);
        place(form, new JLabel("Color:"), 0, 2);
        place(form, tones(), 1, 2);

        JButton save = Dialogs.save(() -> save(onSave));
        JButton cancel = Dialogs.cancel(this);
        Dialogs.fill(this, form, onRemove == null ? Dialogs.confirming(this, save, cancel)
                : Dialogs.confirming(this, save, remove(onRemove), cancel));
        pack();
        setLocationRelativeTo(owner);
    }

    static StarMapPinDialog forNew(Window owner, String name, Pin proposed, Consumer<Pin> onSave) {
        return new StarMapPinDialog(owner, "New Pin", name, proposed, onSave, null);
    }

    static StarMapPinDialog forChange(Window owner, String name, Pin pin, Consumer<Pin> onSave, Runnable onRemove) {
        return new StarMapPinDialog(owner, "Change Pin", name, pin, onSave, onRemove);
    }

    private static void place(JPanel form, JComponent component, int column, int row) {
        GridBagConstraints place = new GridBagConstraints();
        place.gridx = column;
        place.gridy = row;
        place.gridwidth = row == 0 ? 2 : 1;
        place.weightx = column;
        place.anchor = GridBagConstraints.WEST;
        place.fill = column == 0 ? GridBagConstraints.NONE : GridBagConstraints.HORIZONTAL;
        place.insets = new Insets(row == 0 ? 0 : 8, 0, 0, column == 0 ? 10 : 0);
        form.add(component, place);
    }

    private JPanel tones() {
        StarMapColors colors = StarMapColors.ofTheme();
        ButtonGroup group = new ButtonGroup();
        JPanel tones = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        for (Tone offered : Tone.values()) {
            JToggleButton button = new JToggleButton(offered.mark(colors), offered == tone);
            button.putClientProperty("JButton.buttonType", "toolBarButton");
            button.setToolTipText(offered.toString());
            button.getAccessibleContext().setAccessibleName(offered.toString());
            button.addActionListener(e -> tone = offered);
            group.add(button);
            tones.add(button);
        }
        return tones;
    }

    private JButton remove(Runnable onRemove) {
        JButton button = new JButton("Remove Pin", Icons.REMOVE);
        button.addActionListener(e -> {
            dispose();
            onRemove.run();
        });
        return button;
    }

    private static boolean fits(String note) {
        return note.strip().length() <= LONGEST_NOTE;
    }

    private void save(Consumer<Pin> onSave) {
        if (fits(noteField.getText())) {
            dispose();
            onSave.accept(new Pin(system, tone, noteField.getText()));
        } else {
            Inputs.reject(noteField, "A note has at most " + LONGEST_NOTE + " letters");
        }
    }
}
