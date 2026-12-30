package com.evefarm.ui;

import com.evefarm.model.MarketPrice;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.MarketPriceService;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.Tile;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.column.Change;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.IskFormatter;

import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.util.Map;
import java.util.function.IntConsumer;

final class PriceStrip extends JPanel {

    private static final int ICON = 20;

    private final transient ItemIconService icons;
    private final transient IntConsumer open;

    PriceStrip(ItemIconService icons, IntConsumer open) {
        super(new WrapFlowLayout(2, 2));
        this.icons = icons;
        this.open = open;
        setOpaque(false);
    }

    void show(Map<Integer, String> items, Prices prices, MarketPrice price) {
        removeAll();
        items.forEach((typeId, name) -> add(tile(typeId, name, prices.price(typeId, price), prices.change(typeId))));
        revalidate();
        repaint();
    }

    private Tile tile(int typeId, String name, Double price, Double change) {
        JLabel worth = new JLabel(price == null ? "-" : IskFormatter.formatPlain(price),
                icons.liveImage(EveImage.item(typeId), ICON), JLabel.LEADING);
        worth.setIconTextGap(6);
        Tile tile = new Tile(Layouts.border(5, 0));
        tile.setBorder(Borders.empty(3, 6, 3, 6));
        tile.add(worth, BorderLayout.CENTER);
        if (change != null) {
            Change moved = new Change(change);
            JLabel trend = new JLabel(moved.toString());
            trend.setForeground(TableStyler.colorOf(moved, UiColors.muted()));
            tile.add(trend, BorderLayout.EAST);
        }
        tile.setToolTipText(describe(name, price, change));
        tile.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        tile.fill(null, Tile.pointedInOpened(this), tile);
        Clicks.each(tile, point -> tile.contains(point) ? typeId : null, open::accept);
        return tile;
    }

    static String describe(String name, Double price, Double change) {
        String text = name + ": " + (price == null ? "no price" : IskFormatter.format(price));
        if (change != null) {
            text += ", " + new Change(change).inWords() + " in " + MarketPriceService.PRICE_DAYS + " days";
        }
        return text + ". Click to see its price history";
    }
}
