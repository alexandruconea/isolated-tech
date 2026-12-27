package com.evefarm.ui;

import com.evefarm.model.MarketPrice;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.PlanetScheme.Item;
import com.evefarm.service.PlanetScheme.Kind;
import com.evefarm.service.PlanetScheme.Node;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.Tile;
import com.evefarm.ui.base.UiColors;
import com.evefarm.util.IskFormatter;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.function.IntConsumer;

import static com.evefarm.ui.CardParts.clipped;
import static com.evefarm.ui.CardParts.muted;
import static com.evefarm.ui.CardParts.transparent;

final class PlanetFacts extends Tile {

    private static final int PICTURE = 44;
    private static final Icon NOTHING_CHOSEN = FontAwesome.icon("sitemap", UiColors::muted, PICTURE);

    private final transient ItemIconService icons;
    private final JLabel picture = new JLabel(NOTHING_CHOSEN);
    private final JLabel title = Titles.headline(new JLabel(" "));
    private final JLabel kind = muted(clipped(" "));
    private final JLabel first = clipped(" ");
    private final JLabel second = clipped(" ");
    private final JLabel price = Titles.headline(new JLabel(" ", SwingConstants.RIGHT));
    private final JLabel traded = new JLabel(" ", SwingConstants.RIGHT);
    private final JButton planButton = new JButton("Plan This", Icons.CALCULATOR);
    private final JButton historyButton = new JButton("Price History", Icons.CHART);
    private int typeId;

    PlanetFacts(ItemIconService icons, IntConsumer onPlan, IntConsumer onPriceHistory) {
        super(new BorderLayout(14, 0));
        this.icons = icons;
        fill(opened(this));
        setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        traded.setForeground(UiColors.muted());
        planButton.setToolTipText("See how your characters could make it");
        planButton.addActionListener(e -> onPlan.accept(typeId));
        historyButton.setToolTipText("See how its price has changed");
        historyButton.addActionListener(e -> onPriceHistory.accept(typeId));

        JPanel name = transparent(new JPanel(new BorderLayout(10, 0)));
        name.add(title, BorderLayout.WEST);
        name.add(kind, BorderLayout.CENTER);
        JPanel texts = transparent(new JPanel(new GridLayout(3, 1)));
        texts.add(name);
        texts.add(first);
        texts.add(second);
        JPanel prices = transparent(new JPanel(new GridLayout(2, 1)));
        prices.add(price);
        prices.add(traded);
        JPanel side = transparent(new JPanel(new GridBagLayout()));
        GridBagConstraints place = new GridBagConstraints();
        side.add(prices, place);
        place.insets = new Insets(0, 14, 0, 0);
        side.add(planButton, place);
        place.insets = new Insets(0, 8, 0, 0);
        side.add(historyButton, place);
        add(picture, BorderLayout.WEST);
        add(texts, BorderLayout.CENTER);
        add(side, BorderLayout.EAST);
    }

    private void show(Integer item, Prices prices, MarketPrice wanted) {
        Double value = item == null ? null : prices.price(item, wanted);
        Double perDay = item == null ? null : prices.soldPerDay(item);
        price.setText(item == null ? " " : value == null ? "No price" : IskFormatter.format(value));
        traded.setText(item == null ? " " : "in " + prices.place().name() + (perDay == null ? ""
                : ", " + Text.count(Math.round(perDay)) + " sold a day"));
    }

    void show(Node node, PlanetNodeText text, Prices prices, MarketPrice wanted, boolean kept) {
        Integer item = node instanceof Item(int id) ? id : null;
        typeId = item == null ? 0 : item;
        picture.setIcon(switch (node) {
            case null -> NOTHING_CHOSEN;
            case Kind(var type) -> icons.liveImage(EveImage.item(type.typeId()), PICTURE);
            case Item(int id) -> icons.liveImage(EveImage.item(id), PICTURE);
        });
        title.setText(text.title());
        kind.setText(text.kind());
        first.setText(text.first());
        second.setText(text.second());
        second.setForeground(text.warning() ? UiColors.danger() : UiColors.muted());
        show(item, prices, wanted);
        historyButton.setVisible(kept && item != null);
        planButton.setVisible(kept && text.product());
    }
}
