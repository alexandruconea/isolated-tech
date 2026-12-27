package com.evefarm.ui;

import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PlanetReport;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.util.DateUtil;
import com.evefarm.util.IskFormatter;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static com.evefarm.ui.CardParts.Column;
import static com.evefarm.ui.CardParts.FixedWidth;
import static com.evefarm.ui.CardParts.GAP;
import static com.evefarm.ui.CardParts.clipped;
import static com.evefarm.ui.CardParts.muted;
import static com.evefarm.ui.CardParts.row;
import static com.evefarm.ui.CardParts.shrinkable;
import static com.evefarm.ui.CardParts.transparent;

final class PlanetaryCard {

    static final int CARD_WIDTH = 340;

    private static final int PICTURE = 40;
    private static final int PORTRAIT = 32;
    private static final int ITEM = ItemIconService.RENDER_SIZE;
    private static final int STATUS_ICON = 14;
    private static final int STATUS_LINES = 3;
    private static final int PADDING = 10;
    private static final int SECTION_GAP = 12;
    private static final int ROW_GAP = 4;
    private static final int BAR_GAP = 2;
    private static final double ALMOST_FULL = 0.8;
    private static final double FULL = 0.95;

    private final ItemIconService icons;
    private final PlanetCatalog catalog;
    private final Map<Integer, Double> prices;
    private final Instant now;
    private final Instant at;

    PlanetaryCard(ItemIconService icons, PlanetCatalog catalog, Map<Integer, Double> prices, Instant now,
                  Instant at) {
        this.icons = icons;
        this.catalog = catalog;
        this.prices = prices;
        this.now = now;
        this.at = at;
    }

    JComponent component(PlanetColony colony, List<PlanetReport.Problem> problems, PlanetReport.Snapshot snapshot) {
        Column body = new Column();
        body.stack(header(colony), PADDING);
        body.stack(status(problems, snapshot), GAP);
        if (!snapshot.extractors().isEmpty()) {
            body.stack(Titles.section("Extractors"), SECTION_GAP);
            snapshot.extractors().forEach(extractor -> body.stack(extractor(extractor), ROW_GAP));
        }
        if (!snapshot.factories().isEmpty()) {
            body.stack(Titles.section("Factories"), SECTION_GAP);
            snapshot.factories().forEach(group -> body.stack(factories(group), ROW_GAP));
        }
        if (!snapshot.storages().isEmpty()) {
            body.stack(Titles.section("Storage"), SECTION_GAP);
            snapshot.storages().forEach(storage -> body.stack(storage(storage), ROW_GAP));
        }
        CardPanel card = new CardPanel(new BorderLayout(0, SECTION_GAP));
        card.add(body, BorderLayout.NORTH);
        card.add(footer(colony, snapshot), BorderLayout.SOUTH);
        return new FixedWidth(card, CARD_WIDTH);
    }

    static double value(Map<Integer, Long> contents, Map<Integer, Double> prices) {
        return contents.entrySet().stream()
                .mapToDouble(entry -> entry.getValue() * prices.getOrDefault(entry.getKey(), 0.0))
                .sum();
    }

    private JComponent header(PlanetColony colony) {
        String type = Text.titleCase(colony.planetType()) + " planet";
        JLabel planet = new JLabel(icons.liveImage(EveImage.item(colony.planetTypeId()), PICTURE));
        planet.setToolTipText(type);

        JLabel name = new ClippedLabel();
        name.setText(PlanetReport.colonyName(colony));
        Titles.headline(name);
        shrinkable(name);
        String security = colony.security() == null ? "" : String.format(Locale.US, " %.1f", colony.security());
        JLabel where = muted(clipped(type + " · " + colony.systemName() + security));
        JPanel texts = transparent(new JPanel(new GridLayout(2, 1)));
        texts.add(name);
        texts.add(where);

        JLabel owner = new JLabel(icons.liveImage(EveImage.portrait(colony.characterId()), PORTRAIT));
        owner.setToolTipText(colony.characterName() + ", command center level " + colony.upgradeLevel());
        return row(planet, texts, owner);
    }

    private JComponent status(List<PlanetReport.Problem> problems, PlanetReport.Snapshot snapshot) {
        List<PlanetReport.Problem> ordered = problems.stream()
                .sorted(Comparator.comparing((PlanetReport.Problem problem) -> problem.urgency(at))
                        .thenComparing(PlanetReport.Problem::at, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
        Column lines = new Column();
        if (ordered.isEmpty()) {
            boolean working = !snapshot.extractors().isEmpty() || !snapshot.factories().isEmpty();
            JLabel fine = clipped(working ? "Running" : "Nothing to run here");
            fine.setIcon(FontAwesome.icon(working ? "play" : "circle-info",
                    working ? UiColors::success : UiColors::muted, STATUS_ICON));
            lines.stack(fine, 0);
        }
        ordered.stream().limit(STATUS_LINES).forEach(problem -> lines.stack(problemLine(problem), BAR_GAP));
        if (ordered.size() > STATUS_LINES) {
            JLabel more = muted(new JLabel("and " + (ordered.size() - STATUS_LINES) + " more"));
            more.setToolTipText(ordered.stream().skip(STATUS_LINES)
                    .map(problem -> PlanetReport.describe(problem, catalog, at))
                    .collect(Collectors.joining("\n")));
            lines.stack(more, BAR_GAP);
        }
        return lines;
    }

    private JLabel problemLine(PlanetReport.Problem problem) {
        PlanetReport.Urgency urgency = problem.urgency(at);
        Supplier<Color> color = switch (urgency) {
            case NOW -> UiColors::danger;
            case SOON -> UiColors::warning;
            case LATER -> UiColors::muted;
        };
        JLabel label = clipped(PlanetReport.describe(problem, catalog, at));
        label.setIcon(FontAwesome.icon(urgency == PlanetReport.Urgency.LATER ? "circle-info" : "triangle-exclamation",
                color, STATUS_ICON));
        if (urgency != PlanetReport.Urgency.SOON) {
            label.setForeground(color.get());
        }
        if (problem.at() != null) {
            label.setToolTipText(DateUtil.format(problem.at()));
        }
        return label;
    }

    private JComponent extractor(PlanetReport.Extractor extractor) {
        if (extractor.ends() == null) {
            return row(new JLabel(icons.liveImage(null, ITEM)), muted(clipped("Extractor without a program")), null);
        }
        boolean running = extractor.ends().isAfter(at);
        JLabel rate = new JLabel(running ? Text.count(extractor.perHour()) + "/h" : "stopped");
        if (!running) {
            rate.setForeground(UiColors.danger());
        }
        long total = Duration.between(extractor.started(), extractor.ends()).toSeconds();
        double elapsed = total <= 0 ? 1
                : Math.clamp(Duration.between(extractor.started(), at).toSeconds() / (double) total, 0, 1);
        JLabel ends = muted(new JLabel(running
                ? "ends in " + DateUtil.span(Duration.between(at, extractor.ends()))
                : "ended " + DateUtil.span(Duration.between(extractor.ends(), at)) + " ago"));
        ends.setToolTipText(DateUtil.format(extractor.ends()));
        JPanel progress = row(null, new ShareBar(elapsed), ends);
        progress.setBorder(BorderFactory.createEmptyBorder(0, ITEM + GAP, 0, 0));

        Column column = new Column();
        column.stack(row(picture(extractor.productTypeId()),
                clipped(catalog.item(extractor.productTypeId()).name()), rate), 0);
        column.stack(progress, BAR_GAP);
        return column;
    }

    private JComponent factories(PlanetReport.Factories group) {
        String product = catalog.item(group.outputTypeId()).name();
        String running = group.producing() + "/" + group.count();
        JLabel rate = new JLabel(group.producing() == 0 ? running + " idle"
                : running + " · " + Text.count(group.perHour()) + "/h");
        if (group.producing() == 0) {
            muted(rate);
        }
        rate.setToolTipText(group.producing() + " of " + group.count() + " factories are making " + product
                + (group.producing() == 0 ? "" : ", " + Text.count(group.perHour()) + " an hour"));
        return row(picture(group.outputTypeId()), clipped(product), rate);
    }

    private JComponent storage(PlanetReport.Storage storage) {
        double share = storage.capacity() <= 0 ? 0 : Math.min(1, storage.used() / storage.capacity());
        Supplier<Color> color = share >= FULL ? UiColors::danger
                : share >= ALMOST_FULL ? UiColors::warning : Icons::accent;
        JLabel amount = new JLabel(Text.count(Math.round(storage.used())) + " / "
                + Text.count(Math.round(storage.capacity())) + " m³");
        Column column = new Column();
        column.stack(row(null, clipped(PlanetReport.storageName(catalog.item(storage.typeId()))), amount), 0);
        column.stack(new ShareBar(share, color), BAR_GAP);
        if (!storage.contents().isEmpty()) {
            column.stack(contents(storage.contents()), BAR_GAP);
        }
        return column;
    }

    private JComponent contents(Map<Integer, Long> held) {
        JPanel items = transparent(new JPanel(new WrapFlowLayout(0, BAR_GAP)));
        held.entrySet().stream()
                .sorted(Comparator.comparingDouble((Map.Entry<Integer, Long> entry) ->
                        -entry.getValue() * catalog.item(entry.getKey()).volume()))
                .forEach(entry -> {
                    JLabel item = new JLabel(Text.count(entry.getValue()));
                    item.setIcon(picture(entry.getKey()).getIcon());
                    item.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, SECTION_GAP));
                    double worth = entry.getValue() * prices.getOrDefault(entry.getKey(), 0.0);
                    item.setToolTipText(catalog.item(entry.getKey()).name() + ": " + Text.count(entry.getValue())
                            + " units, " + Text.count(Math.round(
                            entry.getValue() * catalog.item(entry.getKey()).volume())) + " m³"
                            + (worth > 0 ? ", " + IskFormatter.format(worth) : ""));
                    items.add(item);
                });
        return items;
    }

    private JComponent footer(PlanetColony colony, PlanetReport.Snapshot snapshot) {
        String viewed = colony.lastUpdate() == null ? ""
                : " · viewed " + DateUtil.span(Duration.between(colony.lastUpdate(), now)) + " ago";
        JLabel seen = muted(clipped(colony.characterName() + viewed));
        if (colony.lastUpdate() != null) {
            seen.setToolTipText("EVE works a colony out only when you view it in the game. This is what it was on "
                    + DateUtil.format(colony.lastUpdate())
                    + ";\nIsolated Tech calculates what has happened since.");
        }
        double worth = snapshot.storages().stream()
                .mapToDouble(storage -> value(storage.contents(), prices))
                .sum();
        JLabel stored = muted(new JLabel(worth > 0 ? IskFormatter.format(worth) : ""));
        stored.setToolTipText(worth > 0 ? "What the storage of this colony is worth at your prices" : null);
        JPanel footer = row(null, seen, stored);
        footer.setBorder(BorderFactory.createEmptyBorder(0, 0, PADDING, 0));
        return footer;
    }

    private JLabel picture(int typeId) {
        return new JLabel(icons.liveImage(EveImage.item(typeId), ITEM));
    }
}
