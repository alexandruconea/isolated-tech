package com.evefarm.ui;

import com.evefarm.model.PlanetSystem;
import com.evefarm.service.PlanetAdvisor.Advice;
import com.evefarm.service.PlanetAdvisor.Buying;
import com.evefarm.service.PlanetAdvisor.Change;
import com.evefarm.service.PlanetAdvisor.OneMoreCharacter;
import com.evefarm.service.PlanetAdvisor.Training;
import com.evefarm.service.PlanetAnalysis.Chosen;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetPlaces.Nearest;
import com.evefarm.service.PlanetPlanService;
import com.evefarm.ui.CardParts.Column;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.Tile;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.RomanNumerals;
import com.evefarm.util.Text;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.util.Set;
import java.util.function.Consumer;

final class PlanetAdviceList extends JPanel {

    private static final int GAP = 6;
    private static final int ICON = 14;

    private final transient Consumer<Change> apply;

    PlanetAdviceList(Consumer<Change> apply) {
        super(new BorderLayout());
        this.apply = apply;
    }

    void show(Chosen chosen, PlanetChains chains) {
        removeAll();
        Column lines = new Column();
        for (Nearest nearest : chosen.nearest()) {
            lines.stack(tile(FontAwesome.icon("location-dot", UiColors::warning, ICON),
                    chains.name(nearest.rawTypeId()) + " isn't here", closest(nearest)), GAP);
        }
        Set<Integer> notHere = chosen.option().plan().notHere();
        notHere.stream().filter(raw -> chosen.nearest().stream().noneMatch(near -> near.rawTypeId() == raw))
                .forEach(raw -> lines.stack(tile(FontAwesome.icon("location-dot", UiColors::warning, ICON),
                        chains.name(raw) + " isn't here", "What is made from it has to be bought"), GAP));
        for (Advice advice : chosen.advice()) {
            lines.stack(tile(advice, chains), GAP);
        }
        if (lines.getComponentCount() == 0) {
            JLabel nothing = UiColors.mutedLabel("Nothing would bring noticeably more.");
            lines.stack(nothing, GAP);
        }
        add(lines, BorderLayout.NORTH);
        revalidate();
        repaint();
    }

    private static String closest(Nearest nearest) {
        PlanetSystem system = nearest.system();
        return "The nearest is " + system.nameOf(nearest.planet()) + " (" + nearest.planet().type() + "), "
                + PlanetText.jumps(nearest.jumps()) + " away";
    }

    private JComponent tile(Advice advice, PlanetChains chains) {
        String gain = OreValuesTableModel.change(advice.share()) + (advice.iskPerDay() == null ? ""
                : "  ·  " + Figures.isk(advice.iskPerDay()) + " more a day");
        Tile tile = tile(FontAwesome.icon("arrow-trend-up", UiColors::success, ICON), describe(advice.change(), chains),
                gain);
        if (!(advice.change() instanceof Training)) {
            tile.fill(Tile.opened(tile), Tile.pointedInOpened(tile), tile);
            tile.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            tile.setToolTipText("Click to plan with it");
            Clicks.each(tile, point -> tile.contains(point) ? advice.change() : null, apply);
        }
        return tile;
    }

    static String describe(Change change, PlanetChains chains) {
        return switch (change) {
            case Training training -> "Train " + (training.skillId() == PlanetPlanService.COMMAND_CENTER_UPGRADES
                    ? "Command Center Upgrades " : "Interplanetary Consolidation ")
                    + RomanNumerals.of(training.level()) + " on " + training.character();
            case OneMoreCharacter ignored -> "Add one more character";
            case Buying buying -> "Buy " + chains.name(buying.typeId()) + " instead of making it";
        };
    }

    private static Tile tile(Icon icon, String what, String detail) {
        Tile tile = Tile.open(Layouts.border(8, 2));
        tile.setBorder(Borders.empty(6, 10, 6, 10));
        JLabel title = new JLabel("<html>" + Text.escapeHtml(what) + "</html>", icon, JLabel.LEADING);
        title.setIconTextGap(8);
        JLabel note = UiColors.mutedLabel("<html>" + Text.escapeHtml(detail) + "</html>");
        note.setBorder(Borders.empty(0, ICON + 8, 0, 0));
        tile.add(title, BorderLayout.NORTH);
        tile.add(note, BorderLayout.CENTER);
        return tile;
    }
}
