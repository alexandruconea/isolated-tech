package com.evefarm.ui;

import com.evefarm.service.CloneService;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.UiColors;
import com.evefarm.util.DateUtil;
import com.evefarm.util.IskFormatter;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static com.evefarm.ui.CardParts.Column;
import static com.evefarm.ui.CardParts.FixedWidth;
import static com.evefarm.ui.CardParts.GAP;
import static com.evefarm.ui.CardParts.clipped;
import static com.evefarm.ui.CardParts.muted;
import static com.evefarm.ui.CardParts.row;
import static com.evefarm.ui.CardParts.shrinkable;
import static com.evefarm.ui.CardParts.transparent;

final class CloneCard {

    static final int CARD_WIDTH = 340;

    private static final int PORTRAIT = 40;
    private static final int ITEM = ItemIconService.RENDER_SIZE;
    private static final int STATUS_ICON = 14;
    private static final int PADDING = 10;
    private static final int SECTION_GAP = 12;
    private static final int ROW_GAP = 4;
    private static final int SLOT_WIDTH = 18;

    private final ItemIconService icons;
    private final Instant now;
    private final Predicate<String> open;
    private final Consumer<String> toggle;

    CloneCard(ItemIconService icons, Instant now, Predicate<String> open, Consumer<String> toggle) {
        this.icons = icons;
        this.now = now;
        this.open = open;
        this.toggle = toggle;
    }

    static String key(long characterId, long cloneId) {
        return characterId + ":" + cloneId;
    }

    static boolean canJump(CloneService.Overview overview, Instant now) {
        return overview.readyAt() == null || !overview.readyAt().isAfter(now);
    }

    static double worth(CloneService.Overview overview) {
        return overview.current().value()
                + overview.jumpClones().stream().mapToDouble(CloneService.CloneView::value).sum();
    }

    JComponent component(CloneService.Overview overview) {
        Column body = new Column();
        body.stack(header(overview), PADDING);
        body.stack(status(overview), GAP);
        body.stack(title("Current clone", overview.current().value()), SECTION_GAP);
        implants(body, overview.current().implants());
        body.stack(title("Jump clones (" + overview.jumpClones().size() + ")", 0), SECTION_GAP);
        if (overview.jumpClones().isEmpty()) {
            body.stack(muted(new JLabel("No jump clones")), ROW_GAP);
        }
        overview.jumpClones().forEach(clone -> body.stack(jumpClone(overview.characterId(), clone), ROW_GAP));
        CardPanel card = new CardPanel(new BorderLayout(0, SECTION_GAP));
        card.add(body, BorderLayout.NORTH);
        card.add(footer(overview), BorderLayout.SOUTH);
        return new FixedWidth(card, CARD_WIDTH);
    }

    private JComponent header(CloneService.Overview overview) {
        JLabel portrait = new JLabel(icons.liveImage(EveImage.portrait(overview.characterId()), PORTRAIT));
        JLabel name = clipped(overview.characterName());
        Titles.headline(name);
        shrinkable(name);
        JLabel home = muted(clipped(overview.home().isEmpty() ? "No home station" : "Home: " + overview.home()));
        home.setToolTipText(overview.home().isEmpty() ? null : overview.home());
        JPanel texts = transparent(new JPanel(new GridLayout(2, 1)));
        texts.add(name);
        texts.add(home);
        return row(portrait, texts, null);
    }

    private JComponent status(CloneService.Overview overview) {
        boolean ready = canJump(overview, now);
        JLabel label = clipped(ready ? "Can jump clone now"
                : "Next clone jump in " + DateUtil.span(Duration.between(now, overview.readyAt())));
        label.setIcon(FontAwesome.icon(ready ? "play" : "circle-info",
                ready ? UiColors::success : UiColors::warning, STATUS_ICON));
        if (overview.lastCloneJump() != null) {
            label.setToolTipText("Last clone jump on " + DateUtil.format(overview.lastCloneJump())
                    + (ready ? "" : ", ready on " + DateUtil.format(overview.readyAt())));
        }
        return label;
    }

    private JComponent title(String text, double value) {
        JLabel worth = muted(new JLabel(value > 0 ? IskFormatter.format(value) : ""));
        worth.setToolTipText(value > 0 ? "What its implants are worth at your prices" : null);
        return row(null, Titles.section(text), worth);
    }

    private void implants(Column column, List<CloneService.Implant> implants) {
        if (implants.isEmpty()) {
            column.stack(muted(new JLabel("No implants")), ROW_GAP);
        }
        implants.forEach(implant -> column.stack(implant(implant), ROW_GAP));
    }

    private JComponent implant(CloneService.Implant implant) {
        JLabel slot = muted(new JLabel(implant.slot() > 0 ? String.valueOf(implant.slot()) : "",
                SwingConstants.RIGHT));
        slot.setPreferredSize(new Dimension(SLOT_WIDTH, slot.getPreferredSize().height));
        JLabel picture = new JLabel(icons.liveImage(EveImage.item(implant.typeId()), ITEM));
        JPanel west = row(slot, picture, null);
        JLabel name = clipped(implant.name());
        name.setToolTipText(implant.name()
                + (implant.slot() > 0 ? ", slot " + implant.slot() : "")
                + (implant.price() > 0 ? ", " + IskFormatter.format(implant.price()) : ""));
        return row(west, name, null);
    }

    private JComponent jumpClone(long characterId, CloneService.CloneView clone) {
        String key = key(characterId, clone.cloneId());
        String implants = clone.implants().isEmpty() ? "No implants"
                : clone.implants().size() + (clone.implants().size() == 1 ? " implant" : " implants")
                + (clone.value() > 0 ? " · " + IskFormatter.format(clone.value()) : "");
        TileLine header = new TileLine(FontAwesome.icon("location-dot", UiColors::muted, STATUS_ICON),
                clone.location().isEmpty() ? "Unknown place" : clone.location(),
                clone.name().isEmpty() ? implants : clone.name() + " · " + implants);
        header.setToolTipText(clone.location());
        FoldCard card = new FoldCard(header, () -> toggle.accept(key));
        if (open.test(key)) {
            Column details = new Column();
            details.setBorder(BorderFactory.createEmptyBorder(0, TileLine.PADDING, TileLine.PADDING,
                    TileLine.PADDING));
            implants(details, clone.implants());
            card.open(details);
        }
        return card;
    }

    private JComponent footer(CloneService.Overview overview) {
        JLabel read = muted(clipped(overview.updated() == null ? ""
                : "Read " + DateUtil.span(Duration.between(overview.updated(), now)) + " ago"));
        double worth = worth(overview);
        JLabel total = muted(new JLabel(worth > 0 ? IskFormatter.format(worth) : ""));
        total.setToolTipText(worth > 0 ? "What all the implants of this character are worth at your prices" : null);
        JPanel footer = row(null, read, total);
        footer.setBorder(BorderFactory.createEmptyBorder(0, 0, PADDING, 0));
        return footer;
    }
}
