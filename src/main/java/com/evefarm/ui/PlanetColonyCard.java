package com.evefarm.ui;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.ColonyDesign;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetPlan;
import com.evefarm.service.PlanetPlan.Colony;
import com.evefarm.ui.CardParts.Column;
import com.evefarm.ui.CardParts.FixedWidth;
import com.evefarm.ui.base.UiColors;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.evefarm.ui.CardParts.clipped;
import static com.evefarm.ui.CardParts.muted;
import static com.evefarm.ui.CardParts.row;
import static com.evefarm.ui.CardParts.transparent;

final class PlanetColonyCard {

    static final int WIDTH = 270;

    private static final int PICTURE = 36;
    private static final int PADDING = 8;
    private static final int SECTION_GAP = 9;
    private static final int ROW_GAP = 3;

    private final ItemIconService icons;
    private final PlanetChains chains;
    private final int visitDays;

    PlanetColonyCard(ItemIconService icons, PlanetChains chains, int visitDays) {
        this.icons = icons;
        this.chains = chains;
        this.visitDays = visitDays;
    }

    JComponent component(Colony colony) {
        ColonyDesign design = colony.design();
        Column body = new Column();
        body.stack(header(colony), PADDING);
        section(body, "Extract", design.heads(), (raw, heads) -> line(raw, Text.count(heads, "head"),
                PlanetBuilding.EXTRACTOR_HEAD.counted(heads) + " on " + chains.name(raw)));
        section(body, "Make", design.factories(), this::factories);
        section(body, "Bring " + everyVisit(), design.brought(), this::carried);
        section(body, "Take " + everyVisit(), design.takenAway(), this::carried);

        CardPanel card = new CardPanel(new BorderLayout(0, SECTION_GAP));
        card.add(body, BorderLayout.NORTH);
        card.add(footer(design), BorderLayout.SOUTH);
        return new FixedWidth(card, WIDTH);
    }

    private interface Line<T> {

        JComponent of(int typeId, T amount);
    }

    private static <T> void section(Column body, String title, Map<Integer, T> items, Line<T> line) {
        if (!items.isEmpty()) {
            body.stack(Titles.section(title), SECTION_GAP);
            items.forEach((typeId, amount) -> body.stack(line.of(typeId, amount), ROW_GAP));
        }
    }

    private String everyVisit() {
        return visitDays == 1 ? "every day" : "every " + visitDays + " days";
    }

    private JComponent header(Colony colony) {
        JLabel planet = new JLabel(icons.liveImage(EveImage.item(colony.planet().type().typeId()), PICTURE));
        JLabel name = clipped(colony.name());
        Titles.bold(name);
        JLabel where = muted(clipped(colony.planet().type() + " · " + colony.system().security()));
        where.setToolTipText(colony.planet().type() + " planet with a radius of "
                + Text.count(colony.planet().radiusKm()) + " km, in " + colony.system().name());
        JPanel texts = transparent(new JPanel(new GridLayout(2, 1)));
        texts.add(name);
        texts.add(where);
        return row(planet, texts, null);
    }

    private JComponent factories(int typeId, int count) {
        PlanetTier tier = chains.tier(typeId);
        return line(typeId, count + " × " + shortName(tier.madeIn()), tier.madeIn().counted(count) + " making "
                + chains.name(typeId));
    }

    private static String shortName(PlanetBuilding building) {
        return switch (building) {
            case BASIC_FACTORY -> "Basic";
            case ADVANCED_FACTORY -> "Advanced";
            default -> "High-Tech";
        };
    }

    private JComponent carried(int typeId, double perHour) {
        double units = perHour * PlanetPlan.HOURS_PER_DAY * visitDays;
        return line(typeId, PlanetText.units(units), PlanetText.units(units) + " " + chains.name(typeId) + ", "
                + MiningTableModel.formatVolume(units * chains.item(typeId).volume()) + ", at each visit\n"
                + PlanetText.units(perHour) + " an hour");
    }

    private JComponent line(int typeId, String amount, String toolTip) {
        JLabel picture = new JLabel(icons.liveImage(EveImage.item(typeId), ItemIconService.RENDER_SIZE));
        JComponent line = row(picture, clipped(chains.name(typeId)), new JLabel(amount));
        line.setToolTipText(toolTip);
        return line;
    }

    private static JComponent footer(ColonyDesign design) {
        String stores = Stream.of(PlanetBuilding.EXTRACTOR, PlanetBuilding.LAUNCHPAD, PlanetBuilding.STORAGE)
                .filter(building -> design.count(building) > 0)
                .map(building -> building.counted(design.count(building))).collect(Collectors.joining(", "));
        JLabel buildings = muted(clipped(stores));
        buildings.setToolTipText("With " + design.links() + " links between the buildings, and a command center of "
                + "level " + design.site().commandCenter().level() + ". It costs " + Figures.isk(design.cost()));
        Column footer = new Column();
        footer.stack(buildings, 0);
        footer.stack(loads(design), 0);
        footer.setBorder(BorderFactory.createEmptyBorder(0, 0, PADDING, 0));
        return footer;
    }

    private static JComponent loads(ColonyDesign design) {
        JPanel loads = transparent(new JPanel(new GridBagLayout()));
        addLoad(loads, "CPU", design.cpu(), design.site().commandCenter().cpu(), "tf");
        addLoad(loads, "Power", design.power(), design.site().commandCenter().power(), "MW");
        return loads;
    }

    private static void addLoad(JPanel loads, String name, double used, int most, String unit) {
        String toolTip = Text.count(Math.round(used)) + " of " + Text.count(most) + " " + unit;
        List<JComponent> parts = List.of(UiColors.mutedLabel(name), new ShareBar(used / most),
                UiColors.mutedLabel(Math.round(used / most * 100) + "%"));
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = loads.getComponentCount() / parts.size();
        for (JComponent part : parts) {
            part.setToolTipText(toolTip);
            c.weightx = part instanceof ShareBar ? 1 : 0;
            c.fill = part instanceof ShareBar ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
            c.anchor = part == parts.getFirst() ? GridBagConstraints.WEST : GridBagConstraints.EAST;
            c.insets = new Insets(ROW_GAP, part == parts.getFirst() ? 0 : CardParts.GAP, 0, 0);
            loads.add(part, c);
        }
    }

    static List<String> jobs(Colony colony, PlanetChains chains) {
        return colony.design().made().keySet().stream().map(chains::name).toList();
    }
}
