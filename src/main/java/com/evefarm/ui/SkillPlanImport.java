package com.evefarm.ui;

import com.evefarm.model.SkillInfo;
import com.evefarm.model.SkillPlanEntry;
import com.evefarm.model.SkillRequirement;
import com.evefarm.service.SkillCatalogService;
import com.evefarm.service.SkillCatalogService.ItemRequirements;
import com.evefarm.service.SkillPlanText;
import com.evefarm.service.SkillPlanner;
import com.evefarm.ui.scale.Layouts;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Component;
import java.util.List;
import java.util.Map;

final class SkillPlanImport {

    private static final int MOST_UNKNOWN = 15;

    static String askForText(Component near, String planName) {
        JTextArea area = new JTextArea(16, 50);
        JScrollPane scroll = new JScrollPane(area);
        JPanel content = new JPanel(Layouts.border(0, 6));
        area.setToolTipText("One skill per line, for example Caldari Cruiser 4 or Caldari Cruiser IV, or a ship "
                + "fit copied from EVE. The skills it needs are added with their prerequisites.");
        content.add(new JLabel("Paste a skill list or a ship fit:"), BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        return JOptionPane.showConfirmDialog(near, content, "Import into " + planName, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION ? area.getText() : "";
    }

    static ItemRequirements read(String text, Map<Integer, SkillInfo> catalog,
                                 SkillCatalogService skillCatalogService) {
        if (SkillPlanText.isFit(text)) {
            return skillCatalogService.requirementsOfItems(SkillPlanText.fitItemNames(text));
        }
        SkillPlanText.ParsedSkills parsed = SkillPlanText.parseSkills(text, catalog);
        return new ItemRequirements(parsed.skills(), parsed.unknownLines());
    }

    static List<SkillPlanEntry> add(ItemRequirements imported, List<SkillPlanEntry> entries,
                                    Map<Integer, SkillInfo> catalog, Map<Integer, Integer> trained) {
        List<SkillPlanEntry> updated = entries;
        for (SkillRequirement requirement : imported.requirements()) {
            if (catalog.containsKey(requirement.skillId())) {
                updated = SkillPlanner.add(updated, catalog, trained, requirement.skillId(), requirement.level());
            }
        }
        return updated;
    }

    static String summary(int added, List<String> unknownNames) {
        StringBuilder message = new StringBuilder("Added " + added + " skill level(s).");
        if (!unknownNames.isEmpty()) {
            message.append("\n\nNot recognized:\n");
            unknownNames.stream().limit(MOST_UNKNOWN).forEach(name -> message.append(name).append('\n'));
            if (unknownNames.size() > MOST_UNKNOWN) {
                message.append("...");
            }
        }
        return message.toString().strip();
    }

    private SkillPlanImport() {
    }
}
