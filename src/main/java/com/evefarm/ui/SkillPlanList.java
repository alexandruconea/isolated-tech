package com.evefarm.ui;

import com.evefarm.model.EveCharacter;
import com.evefarm.model.SkillPlan;
import com.evefarm.service.SkillService;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.TileList;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class SkillPlanList {

    private final Component near;
    private final SkillService skillService;
    private final Supplier<EveCharacter> selectedCharacter;
    private final Runnable reload;
    private final DefaultListModel<SkillPlan> planListModel = new DefaultListModel<>();
    private final JList<SkillPlan> planList = TileList.of(planListModel,
            shown -> new TileList.Look(null, shown.toString()));
    private final JButton newButton = new JButton("New...", Icons.ADD);
    private final JButton renameButton = new JButton("Rename...");
    private final JButton copyButton = new JButton("Copy...");
    private final JButton deleteButton = new JButton("Delete", Icons.REMOVE);
    private SkillPlan planToOpen;
    private boolean updating;

    SkillPlanList(Component near, SkillService skillService, Supplier<EveCharacter> selectedCharacter,
                  Consumer<SkillPlan> onChosen, Runnable reload) {
        this.near = near;
        this.skillService = skillService;
        this.selectedCharacter = selectedCharacter;
        this.reload = reload;
        planList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        planList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !updating) {
                onChosen.accept(planList.getSelectedValue());
            }
        });
        newButton.addActionListener(e -> newPlan());
        renameButton.addActionListener(e -> renamePlan());
        copyButton.addActionListener(e -> copyPlan());
        deleteButton.addActionListener(e -> deletePlan());
    }

    JPanel pane() {
        JPanel buttons = new JPanel(new GridLayout(2, 2, 4, 4));
        buttons.add(newButton);
        buttons.add(renameButton);
        buttons.add(copyButton);
        buttons.add(deleteButton);
        JPanel pane = new JPanel(new BorderLayout(0, 6));
        pane.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 4));
        pane.add(Titles.section("Plans"), BorderLayout.NORTH);
        pane.add(new JScrollPane(planList), BorderLayout.CENTER);
        pane.add(buttons, BorderLayout.SOUTH);
        return pane;
    }

    boolean isEmpty() {
        return planListModel.isEmpty();
    }

    void offer(boolean hasCharacter, boolean hasPlan) {
        newButton.setEnabled(hasCharacter);
        renameButton.setEnabled(hasPlan);
        copyButton.setEnabled(hasPlan);
        deleteButton.setEnabled(hasPlan);
    }

    SkillPlan show(List<SkillPlan> plans, SkillPlan openBefore) {
        SkillPlan wanted = planToOpen == null ? openBefore : planToOpen;
        planToOpen = null;
        updating = true;
        try {
            planListModel.clear();
            plans.forEach(planListModel::addElement);
            int index = 0;
            for (int i = 0; i < planListModel.size(); i++) {
                if (wanted != null && planListModel.get(i).planId() == wanted.planId()) {
                    index = i;
                }
            }
            if (!planListModel.isEmpty()) {
                planList.setSelectedIndex(index);
            }
        } finally {
            updating = false;
        }
        return planList.getSelectedValue();
    }

    void openNoOther() {
        planToOpen = null;
    }

    private String askName(String title, String initial) {
        Object answer = JOptionPane.showInputDialog(near, "Plan name:", title, JOptionPane.PLAIN_MESSAGE, null,
                null, initial);
        if (answer == null) {
            return null;
        }
        String name = answer.toString().strip();
        return name.isEmpty() ? null : name;
    }

    private void newPlan() {
        EveCharacter character = selectedCharacter.get();
        String name = character == null ? null : askName("New Skill Plan", "Plan " + (planListModel.size() + 1));
        if (name != null) {
            runPlanChange(() -> skillService.createPlan(character.characterId(), name));
        }
    }

    private void renamePlan() {
        SkillPlan current = planList.getSelectedValue();
        String name = current == null ? null : askName("Rename Skill Plan", current.name());
        if (name != null) {
            runPlanChange(() -> {
                skillService.renamePlan(current, name);
                return new SkillPlan(current.planId(), current.characterId(), name);
            });
        }
    }

    private void copyPlan() {
        SkillPlan current = planList.getSelectedValue();
        String name = current == null ? null : askName("Copy Skill Plan", current.name() + " (copy)");
        if (name != null) {
            runPlanChange(() -> skillService.copyPlan(current, name));
        }
    }

    private void deletePlan() {
        SkillPlan current = planList.getSelectedValue();
        if (current == null || JOptionPane.showConfirmDialog(near, "Delete the plan '" + current.name() + "'?",
                "Delete Skill Plan", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        runPlanChange(() -> {
            skillService.deletePlan(current);
            return null;
        });
    }

    private void runPlanChange(Supplier<SkillPlan> change) {
        BackgroundSaver.save(change, changed -> {
            planToOpen = changed;
            reload.run();
        }, "change the skill plans", failure -> JOptionPane.showMessageDialog(near, failure.getMessage(), "Skill Plan",
                JOptionPane.WARNING_MESSAGE));
    }
}
