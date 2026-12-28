package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.MarketPriceService;
import com.evefarm.service.PriceHistoryService;
import com.evefarm.service.PriceListService.Item;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.Icons;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.List;
import java.util.function.IntConsumer;

final class PriceDetails extends JPanel {

    private static final int ICON = 32;
    private static final int ROOMY = 640;

    private final transient TableServices tableServices;
    private final JLabel title = Titles.headline(new JLabel(" "));
    private final JButton yoursButton = new JButton("Add to Your List", Icons.MAIN);
    private final PriceHistoryView view;
    private transient Item item;

    PriceDetails(TableServices tableServices, SettingsDao settings, PriceHistoryService priceHistoryService,
                 MarketPriceService marketPriceService, IntConsumer toggleYours) {
        super(new BorderLayout(0, 4));
        this.tableServices = tableServices;
        this.view = new PriceHistoryView(tableServices, settings, priceHistoryService, (typeId, region, maxAge) ->
                marketPriceService.prices(region, List.of(typeId), maxAge).quotes().get(typeId));
        yoursButton.addActionListener(e -> toggleYours.accept(item.typeId()));
        yoursButton.setVisible(false);
        buildUi();
    }

    private void buildUi() {
        title.setIconTextGap(10);
        title.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0));
        title.putClientProperty("html.disable", Boolean.TRUE);
        JPanel head = new JPanel(new BorderLayout(8, 0));
        head.add(title, BorderLayout.CENTER);
        head.add(yoursButton, BorderLayout.EAST);
        setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 8));
        add(head, BorderLayout.NORTH);
        add(view, BorderLayout.CENTER);
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                view.setCompact(getHeight() < ROOMY || getWidth() < ROOMY);
            }
        });
    }

    void clear(String reason) {
        item = null;
        title.setIcon(null);
        title.setText(" ");
        yoursButton.setVisible(false);
        view.clear(reason);
    }

    void show(Item newItem, MarketPlace region, boolean yours, boolean again) {
        item = newItem;
        title.setIcon(tableServices.icons().liveImage(EveImage.item(newItem.typeId()), ICON));
        title.setText(newItem.name());
        showYours(yours);
        view.show(newItem.typeId(), newItem.name(), region, again);
    }

    void showYours(boolean yours) {
        yoursButton.setVisible(true);
        yoursButton.setText(yours ? "Remove from Your List" : "Add to Your List");
        yoursButton.setIcon(yours ? Icons.REMOVE : Icons.MAIN);
        yoursButton.setToolTipText(yours ? "Take it off your own list" : "Keep it in your own list, to find it fast");
    }
}
