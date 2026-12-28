package com.evefarm.ui;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.MarketTree.Group;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.MarketHistoryService;
import com.evefarm.service.MarketPriceService;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.TableServices;
import com.evefarm.ui.MarketGroupTableModel.Line;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.util.DateUtil;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

final class MarketGroupPane extends JPanel {

    static final int MOST_WITH_SALES = 100;
    static final int MOST_AT_ONCE = 1_000;
    private static final Duration MAX_AGE = Duration.ofMinutes(30);
    private static final String TABLE = "table";
    private static final String QUESTION = "question";
    private static final int ICON = 32;

    record Listing(String name, List<Group> above, Integer picture, List<Item> items) {
    }

    private final transient ItemIconService icons;
    private final transient MarketPriceService prices;
    private final transient MarketHistoryService sales;
    private final transient Function<Item, String> groupOf;
    private final transient MarketActions actions;
    private final JLabel title = Titles.headline(new JLabel(" "));
    private final GroupPath within;
    private final MarketGroupTableModel model = new MarketGroupTableModel();
    private final transient FilteredTable<Line> table;
    private final JLabel questionLabel = new JLabel(" ");
    private final JButton allButton = new JButton("Read All Their Prices", Icons.REFRESH);
    private final CardLayout cards = new CardLayout();
    private final JPanel body = new JPanel(cards);
    private final AtomicInteger generation = new AtomicInteger();
    private transient Listing listing;
    private transient MarketPlace place;
    private transient Map<Integer, Double> soldPerDay = Map.of();
    private boolean allOfThem;

    MarketGroupPane(TableServices tableServices, MarketPriceService prices, MarketHistoryService sales,
                    Function<Item, String> groupOf, MarketActions actions) {
        super(new BorderLayout(0, 4));
        this.icons = tableServices.icons();
        this.prices = prices;
        this.sales = sales;
        this.groupOf = groupOf;
        this.actions = actions;
        within = new GroupPath(actions::show);
        JTable lines = new WideTable();
        JPanel filterBarContainer = new JPanel();
        table = new FilteredTable<>(tableServices, "marketGroup", model, lines, filterBarContainer);
        table.setEmptyText("There is nothing in it.");
        Clicks.twice(lines, point -> model.shownAt(lines, lines.rowAtPoint(point)), line -> actions.show(line.item()));
        allButton.addActionListener(e -> {
            allOfThem = true;
            read(false);
        });
        buildUi(filterBarContainer, lines);
    }

    private void buildUi(JPanel filterBarContainer, JTable lines) {
        title.setIconTextGap(10);
        title.putClientProperty("html.disable", Boolean.TRUE);
        JPanel head = new JPanel(new BorderLayout(8, 2));
        head.setBorder(BorderFactory.createEmptyBorder(8, 10, 0, 8));
        head.add(within, BorderLayout.NORTH);
        head.add(title, BorderLayout.CENTER);
        JPanel list = new JPanel(new BorderLayout(0, 6));
        list.setBorder(BorderFactory.createEmptyBorder(4, 4, 8, 8));
        list.add(filterBarContainer, BorderLayout.NORTH);
        list.add(new JScrollPane(lines), BorderLayout.CENTER);
        questionLabel.setForeground(UiColors.muted());
        JPanel question = new JPanel(new GridBagLayout());
        GridBagConstraints centered = new GridBagConstraints();
        centered.gridx = 0;
        centered.insets = new Insets(4, 4, 4, 4);
        question.add(questionLabel, centered);
        question.add(allButton, centered);
        body.add(list, TABLE);
        body.add(question, QUESTION);
        add(head, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
    }

    void show(Listing newListing, MarketPlace newPlace, boolean again) {
        boolean another = !newListing.equals(listing);
        boolean elsewhere = !newPlace.equals(place);
        listing = newListing;
        place = newPlace;
        title.setText(newListing.name());
        title.setIcon(newListing.picture() == null ? null
                : icons.liveImage(EveImage.item(newListing.picture()), ICON));
        within.show(newListing.above());
        if (another) {
            allOfThem = false;
        }
        if (another || elsewhere) {
            soldPerDay = Map.of();
            table.showRows(lines(Map.of()));
        }
        read(again);
    }

    private List<Line> lines(Map<Integer, MarketQuote> quotes) {
        return listing.items().stream().map(item -> new Line(item, groupOf.apply(item), quotes.get(item.typeId()),
                soldPerDay.get(item.typeId()))).toList();
    }

    private void update(Map<Integer, MarketQuote> quotes) {
        List<Line> lines = lines(quotes);
        if (!lines.equals(model.rows())) {
            table.showRows(lines);
        }
    }

    private void read(boolean again) {
        int current = generation.incrementAndGet();
        List<Integer> typeIds = listing.items().stream().map(Item::typeId).toList();
        boolean tooMany = typeIds.size() > MOST_AT_ONCE && !allOfThem;
        cards.show(body, tooMany ? QUESTION : TABLE);
        questionLabel.setText(Text.count(typeIds.size(), "item") + " are sold in this group. Open one of its groups "
                + "on the left, or read the prices of all of them.");
        if (tooMany || typeIds.isEmpty()) {
            actions.say(" ");
            return;
        }
        String market = place.name();
        actions.say("Reading the prices of " + Text.count(typeIds.size(), "item") + " in " + market + "...");
        MarketPlace in = place;
        BackgroundLoader.load(current, generation, () -> prices.prices(in, typeIds, again ? Duration.ZERO : MAX_AGE),
                read -> {
                    update(read.quotes());
                    if (typeIds.size() > MOST_WITH_SALES) {
                        actions.say(status(read));
                    } else {
                        readSales(current, read, typeIds);
                    }
                }, "the prices of " + listing.name(),
                failure -> actions.say("Couldn't read the prices - see the log."));
    }

    private void readSales(int current, Prices read, List<Integer> typeIds) {
        actions.say(status(read) + " Reading how many are sold each day...");
        BackgroundLoader.load(current, generation, () -> sales.dailyVolumes(read.place().regionId(), typeIds), sold -> {
            soldPerDay = sold;
            update(read.quotes());
            actions.say(status(read));
        }, "the sales of " + listing.name(), failure -> actions.say(status(read)
                + " Couldn't read how many are sold each day - see the log."));
    }

    static String status(Prices read) {
        if (read.readAt() == null) {
            return "The prices in " + read.place().name() + " couldn't be read - see the log.";
        }
        String status = "Prices in " + read.place().name() + " from " + DateUtil.format(read.readAt()) + ".";
        return read.outdated() ? status + " Couldn't read newer ones - see the log." : status;
    }
}
