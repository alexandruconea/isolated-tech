package com.evefarm.ui;

import com.evefarm.model.CharacterAccelerator;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.EveCharacter;
import com.evefarm.service.AcceleratorTracking;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import java.awt.Component;
import java.awt.GridLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

final class SkillsHeader {

    private final Component near;
    private final BiConsumer<CharacterAccelerator, Instant> onEndTyped;
    private final JLabel attributesLabel = new JLabel(" ");
    private final JLabel spLabel = new JLabel(" ");
    private final JLabel acceleratorLabel = new JLabel(" ");
    private final JButton acceleratorButton = new JButton("Accelerator...");
    private CharacterAccelerator accelerator;

    SkillsHeader(Component near, BiConsumer<CharacterAccelerator, Instant> onEndTyped) {
        this.near = near;
        this.onEndTyped = onEndTyped;
        acceleratorButton.putClientProperty("JButton.buttonType", "toolBarButton");
        acceleratorButton.setToolTipText("Set when the cerebral accelerator ends, as EVE shows it");
        acceleratorButton.setVisible(false);
        acceleratorButton.addActionListener(e -> editAccelerator());
    }

    JPanel rows(CharacterCombo characterCombo, JLabel hintLabel) {
        JPanel characterRow = new JPanel(new WrapFlowLayout(6, 0));
        characterRow.add(new JLabel("Character:"));
        characterRow.add(characterCombo);
        characterRow.add(Box.createHorizontalStrut(12));
        characterRow.add(attributesLabel);
        JPanel spRow = new JPanel(new WrapFlowLayout(6, 0));
        spRow.add(spLabel);
        spRow.add(Box.createHorizontalStrut(12));
        spRow.add(acceleratorLabel);
        spRow.add(acceleratorButton);
        spRow.add(Box.createHorizontalStrut(12));
        spRow.add(hintLabel);
        JPanel rows = new JPanel(new GridLayout(0, 1, 0, 4));
        rows.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 8));
        rows.add(characterRow);
        rows.add(spRow);
        return rows;
    }

    int acceleratorBonus() {
        return accelerator == null ? 0 : accelerator.bonus();
    }

    Instant acceleratorEnd() {
        return accelerator == null ? null : accelerator.endsAt();
    }

    void show(EveCharacter character, CharacterSkills skills, CharacterAccelerator newAccelerator) {
        accelerator = newAccelerator;
        updateAcceleratorLabel();
        if (character == null) {
            attributesLabel.setText("Add a character first from File > Characters.");
            spLabel.setText(" ");
        } else if (skills == null) {
            attributesLabel.setText("No skills saved yet for " + character.characterName()
                    + ". Run Update > Skills.");
            spLabel.setText(" ");
        } else {
            attributesLabel.setText(attributesText(skills));
            spLabel.setText(String.format(Locale.US, "%,d SP  ·  %,d unallocated  ·  %s", skills.totalSp(),
                    skills.unallocatedSp(), remapText(skills)));
        }
    }

    private static String attributesText(CharacterSkills skills) {
        String text = CharacterAttributes.NAMES.stream()
                .map(name -> name + " " + skills.attributes().get(name))
                .collect(Collectors.joining("  ·  "));
        return skills.skills().stream().anyMatch(skill -> skill.activeLevel() < skill.trainedLevel())
                ? text + "  ·  Alpha clone - times assume Omega" : text;
    }

    private static String remapText(CharacterSkills skills) {
        int bonus = skills.bonusRemaps() == null ? 0 : skills.bonusRemaps();
        String next;
        try {
            Instant cooldown = skills.remapCooldownDate() == null ? null : Instant.parse(skills.remapCooldownDate());
            next = cooldown == null || cooldown.isBefore(Instant.now()) ? "remap available"
                    : "next remap " + PlanTableModel.formatDate(cooldown);
        } catch (DateTimeParseException e) {
            next = "remap date unknown";
        }
        return bonus > 0 ? next + "  ·  " + Text.count(bonus, "bonus remap") : next;
    }

    private void updateAcceleratorLabel() {
        acceleratorButton.setVisible(accelerator != null);
        if (accelerator == null) {
            acceleratorLabel.setText(" ");
            return;
        }
        String name = (accelerator.name() == null ? "Accelerator" : accelerator.name()) + " +" + accelerator.bonus();
        Instant end = accelerator.endsAt();
        if (end == null) {
            acceleratorLabel.setText(name + "  ·  end unknown - training times assume it lasts");
        } else if (end.isBefore(Instant.now())) {
            acceleratorLabel.setText(name + "  ·  ended " + PlanTableModel.formatDate(end));
        } else {
            acceleratorLabel.setText(name + "  ·  until " + (accelerator.setByUser() ? "" : "about ")
                    + PlanTableModel.formatDate(end));
        }
    }

    private void editAccelerator() {
        CharacterAccelerator current = accelerator;
        if (current == null) {
            return;
        }
        String initial = current.endsAt() == null ? "" : PlanTableModel.formatDate(current.endsAt());
        Object answer = JOptionPane.showInputDialog(near, "<html>When does the +" + current.bonus()
                        + " accelerator end?<br>Type the time left that EVE shows under Active Boosters, for example "
                        + "<b>505:31:31</b> or <b>6d 4h</b>,<br>or the end date and time, for example "
                        + "<b>2026-10-25 18:00</b>.</html>",
                "Accelerator", JOptionPane.PLAIN_MESSAGE, null, null, initial);
        if (answer == null) {
            return;
        }
        Instant end = AcceleratorTracking.parseEnd(answer.toString(), Instant.now(), ZoneId.systemDefault());
        if (end == null) {
            JOptionPane.showMessageDialog(near, "That isn't a time left or a date Isolated Tech understands.",
                    "Accelerator", JOptionPane.WARNING_MESSAGE);
            return;
        }
        accelerator = current.withEnd(end, true);
        updateAcceleratorLabel();
        onEndTyped.accept(current, end);
    }
}
