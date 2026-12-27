package com.evefarm.ui;

import com.evefarm.model.CharacterSkills;
import com.evefarm.model.PlanRow;
import com.evefarm.service.InjectorCalculator;
import com.evefarm.service.PlanCosts;
import com.evefarm.service.PriceService;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.util.IskFormatter;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.GridLayout;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

final class SkillPlanTotals {

    private final PriceService priceService;
    private final AtomicInteger generation = new AtomicInteger();
    private final JLabel totalsLabel = new JLabel(" ");
    private final JLabel booksLabel = new JLabel(" ");
    private final JLabel injectorsLabel = new JLabel(" ");

    SkillPlanTotals(PriceService priceService) {
        this.priceService = priceService;
    }

    JPanel lines() {
        JPanel lines = new JPanel(new GridLayout(0, 1, 0, 2));
        lines.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        lines.add(totalsLabel);
        lines.add(booksLabel);
        lines.add(injectorsLabel);
        return lines;
    }

    void show(List<PlanRow> rows, Set<Integer> booksToBuy, CharacterSkills skills) {
        if (rows.isEmpty()) {
            generation.incrementAndGet();
            totalsLabel.setText(" ");
            booksLabel.setText(" ");
            injectorsLabel.setText(" ");
            return;
        }
        Duration total = rows.stream().map(PlanRow::time).reduce(Duration.ZERO, Duration::plus);
        long sp = rows.stream().mapToLong(PlanRow::spNeeded).sum();
        totalsLabel.setText(String.format(Locale.US, "%d skill level%s  ·  %,d SP  ·  %s  ·  finishes %s",
                rows.size(), rows.size() == 1 ? "" : "s", sp, PlanTableModel.formatDuration(total),
                PlanTableModel.formatDate(rows.getLast().finish())));
        showCosts(sp, booksToBuy, skills);
    }

    private void showCosts(long planSp, Set<Integer> toBuy, CharacterSkills skills) {
        long trainedSp = skills == null ? 0 : skills.totalSp();
        long unallocatedSp = skills == null ? 0 : skills.unallocatedSp();
        booksLabel.setText(toBuy.isEmpty() ? "No skill books to buy."
                : "Skill books to buy: " + toBuy.size() + " (pricing...)");
        injectorsLabel.setText(skills == null ? " " : "Skill injectors to finish it now: pricing...");
        BackgroundLoader.load(generation,
                () -> PlanCosts.estimate(priceService, toBuy, planSp, trainedSp, unallocatedSp), costs -> {
                    if (!toBuy.isEmpty()) {
                        booksLabel.setText("Skill books to buy: " + toBuy.size() + " ("
                                + IskFormatter.format(costs.skillBooks()) + ")");
                    }
                    if (skills != null) {
                        injectorsLabel.setText(injectorText(costs));
                    }
                }, "the skill plan prices", failure -> {
                    booksLabel.setText(toBuy.isEmpty() ? "No skill books to buy."
                            : "Skill books to buy: " + toBuy.size() + " (price unknown)");
                    injectorsLabel.setText(" ");
                });
    }

    private static String injectorText(PlanCosts costs) {
        InjectorCalculator.InjectorPlan injectors = costs.injectors();
        if (injectors.spToInject() <= 0) {
            return "The unallocated skill points cover the whole plan.";
        }
        List<String> parts = new ArrayList<>();
        if (injectors.large() > 0) {
            parts.add(injectors.large() + " Large");
        }
        if (injectors.small() > 0) {
            parts.add(injectors.small() + " Small");
        }
        double cost = costs.injectorsPrice();
        return String.format(Locale.US, "Skill injectors to finish it now: %s (%,d SP)  ·  %s",
                String.join(" + ", parts), injectors.spInjected(),
                cost > 0 ? IskFormatter.format(cost) : "price unknown");
    }
}
