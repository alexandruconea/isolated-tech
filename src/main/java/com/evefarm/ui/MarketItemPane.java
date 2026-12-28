package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketTree.Group;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.model.TradeHub;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.MarketPlaces;
import com.evefarm.service.OrderBookService;
import com.evefarm.service.OrderBookService.Book;
import com.evefarm.service.OrderBookService.Order;
import com.evefarm.service.PriceHistoryService;
import com.evefarm.service.TableServices;
import com.evefarm.service.TradeHubService;
import com.evefarm.ui.Figures.Figure;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Icons;
import com.evefarm.util.DateUtil;
import com.evefarm.util.IskFormatter;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

final class MarketItemPane extends JPanel {

    private static final int ICON = 32;
    private static final int ROOMY = 640;

    private final transient ItemIconService icons;
    private final transient OrderBookService orderBookService;
    private final transient MarketActions actions;
    private final JLabel title = Titles.headline(new JLabel(" "));
    private final GroupPath within;
    private final JButton quickbarButton = new JButton("Add to Quickbar", Icons.MAIN);
    private final Figures figures = new Figures();
    private final OrderBookPane orders;
    private final PriceHistoryView history;
    private final MarketHubsPane hubs;
    private final JTabbedPane tabs = new JTabbedPane();
    private final AtomicInteger generation = new AtomicInteger();
    private transient Item item;
    private transient MarketPlace place;
    private transient Book book;

    MarketItemPane(TableServices tableServices, SettingsDao settings, OrderBookService orderBookService,
                   PriceHistoryService priceHistoryService, TradeHubService tradeHubService, MarketActions actions) {
        super(new BorderLayout(0, 6));
        this.icons = tableServices.icons();
        this.orderBookService = orderBookService;
        this.actions = actions;
        within = new GroupPath(actions::show);
        orders = new OrderBookPane(tableServices, settings);
        history = new PriceHistoryView(tableServices, settings, priceHistoryService, PriceHistoryView.Quotes.NONE);
        hubs = new MarketHubsPane(tradeHubService, tableServices.columns(), hub -> {
            tabs.setSelectedIndex(0);
            actions.showIn(hub);
        });
        quickbarButton.addActionListener(e -> actions.toggleInQuickbar(item));
        buildUi();
    }

    private void buildUi() {
        title.setIconTextGap(10);
        title.putClientProperty("html.disable", Boolean.TRUE);
        JPanel head = new JPanel(new BorderLayout(8, 2));
        head.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0));
        head.add(within, BorderLayout.NORTH);
        head.add(title, BorderLayout.CENTER);
        head.add(quickbarButton, BorderLayout.EAST);
        JPanel data = new JPanel(new BorderLayout(0, 6));
        data.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        data.add(figures, BorderLayout.NORTH);
        data.add(orders, BorderLayout.CENTER);
        history.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        tabs.addTab("Market Data", data);
        tabs.addTab("Price History", null, history, "What was traded in the whole region. EVE counts the trades by "
                + "region, not by station");
        tabs.addTab("Trade Hubs", hubs);
        tabs.addChangeListener(e -> readOpenedTab(false));
        setBorder(BorderFactory.createEmptyBorder(8, 4, 8, 8));
        add(head, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                boolean compact = getHeight() < ROOMY || getWidth() < ROOMY;
                figures.setCompact(compact);
                history.setCompact(compact);
            }
        });
    }

    void show(Item newItem, List<Group> above, MarketPlace newPlace, boolean kept, boolean again) {
        boolean another = !newItem.equals(item) || !newPlace.equals(place);
        item = newItem;
        place = newPlace;
        title.setIcon(icons.liveImage(EveImage.item(newItem.typeId()), ICON));
        title.setText(newItem.name());
        within.show(above);
        showKept(kept);
        if (another) {
            book = null;
            figures.show(List.of());
            orders.clear("Reading the orders...");
        }
        readBook(again);
        readOpenedTab(again);
    }

    void showKept(boolean kept) {
        quickbarButton.setText(kept ? "Remove from Quickbar" : "Add to Quickbar");
        quickbarButton.setIcon(kept ? Icons.REMOVE : Icons.MAIN);
        quickbarButton.setToolTipText(kept ? "Take it off the Quickbar" : "Keep it in the Quickbar, to find it fast");
    }

    private void readOpenedTab(boolean again) {
        if (item != null && tabs.getSelectedComponent() == history) {
            MarketPlace sold = place.whereSold(item.typeId());
            history.show(item.typeId(), item.name(), sold.isRegion() ? sold : MarketPlaces.regionOf(sold), again);
        } else if (item != null && tabs.getSelectedComponent() == hubs) {
            hubs.show(item);
        }
    }

    private void readBook(boolean again) {
        int current = generation.incrementAndGet();
        Item asked = item;
        MarketPlace in = place;
        actions.say("Reading the orders of " + asked.name() + " in " + in.name() + "...");
        BackgroundLoader.load(current, generation, () -> orderBookService.read(in, asked.typeId(), again), read -> {
            show(read);
            readMoreNames(current, read);
        }, "the orders of " + asked.name(), failure -> {
            if (book == null) {
                orders.clear("Couldn't read the orders - see the log.");
            }
            actions.say("Couldn't read the orders of " + asked.name() + " - see the log.");
        });
    }

    private void readMoreNames(int current, Book read) {
        if (!read.unnamed().isEmpty()) {
            BackgroundLoader.load(current, generation, () -> orderBookService.withMoreNames(read),
                    named -> named.ifPresent(more -> {
                        show(more);
                        readMoreNames(current, more);
                    }), "the names of the structures");
        }
    }

    private void show(Book read) {
        actions.say(status(item.name(), read));
        if (!read.equals(book)) {
            figures.show(figures(read));
            orders.show(read, book == null);
            book = read;
        }
    }

    static String status(String name, Book book) {
        String when = "from " + DateUtil.format(book.readAt()) + ".";
        String jumps = " Jumps are counted from " + book.hub().label() + ".";
        if (MarketPlace.isSoldEverywhere(book.typeId())) {
            return name + " has one market for all of New Eden. Its orders are " + when + jumps;
        }
        return "Orders in " + book.market().name() + " " + when + (book.market().isRegion() ? jumps
                : " The buyers are all those you can sell to from its station.");
    }

    static List<Figure> figures(Book book) {
        List<Figure> figures = new ArrayList<>();
        String market = book.market().name();
        Double sell = book.lowestSell();
        Double buy = book.highestBuy();
        if (sell != null) {
            figures.add(new Figure("Lowest sell order", IskFormatter.formatPlain(sell) + " ISK",
                    systemOf(book.sellers().getFirst(), book.hub()), "The cheapest one listed for sale now in "
                    + market));
        }
        if (buy != null) {
            figures.add(new Figure("Highest buy order", IskFormatter.formatPlain(buy) + " ISK",
                    systemOf(book.buyers().getFirst(), book.hub()), "The most a buy order offers now in " + market));
        }
        if (sell != null && buy != null) {
            figures.add(new Figure("Spread", HubPricesTableModel.spread(sell, buy),
                    new CompactIskNumberFormat(2).format(sell - buy) + " ISK",
                    "How far the highest buy order is below the lowest sell order"));
        }
        figures.add(units("For sale", book.sellers(), "How many are listed for sale now in " + market));
        figures.add(units("Wanted", book.buyers(), "How many the buy orders ask for now in " + market));
        return figures;
    }

    private static String systemOf(Order order, TradeHub hub) {
        return "in " + (order.system() == null ? hub.label() : order.system().name());
    }

    private static Figure units(String label, List<Order> orders, String toolTip) {
        long units = orders.stream().mapToLong(Order::units).sum();
        return new Figure(label, new CompactIskNumberFormat(2).format(units), Text.count(orders.size(), "order"),
                toolTip + ": " + Text.count(units));
    }
}
