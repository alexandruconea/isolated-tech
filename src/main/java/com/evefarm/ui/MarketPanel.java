package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketTree;
import com.evefarm.model.MarketTree.Entry;
import com.evefarm.model.MarketTree.Group;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.service.MarketPlaces;
import com.evefarm.service.PriceListService;
import com.evefarm.ui.MarketGroupPane.Listing;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

final class MarketPanel extends TabPanel implements MarketActions {

    private static final int BROWSER_WIDTH = 330;
    private static final int NARROWEST_BROWSER = 200;
    private static final int PAUSE_MILLIS = 150;
    private static final String NOTHING = "nothing";
    private static final String ITEM = "item";
    private static final String GROUP = "group";
    private static final String QUICKBAR = "quickbar";
    private static final String CHOOSE = "Choose an item or a group on the left.";

    private final AppContext appContext;
    private final SettingsDao settings;
    private final PriceListService lists;
    private final MarketCombo placeCombo;
    private final JLabel status = new ClippedLabel();
    private final MarketBrowser browser;
    private final MarketItemPane itemPane;
    private final MarketGroupPane groupPane;
    private final EmptyHint hint = EmptyHint.alone();
    private final CardLayout cards = new CardLayout();
    private final JPanel shownPart = new JPanel(cards);
    private final Timer pause = new Timer(PAUSE_MILLIS, e -> showChosen(false));
    private final AtomicInteger reading = new AtomicInteger();
    private MarketTree tree = MarketTree.EMPTY;
    private String chosen;

    MarketPanel(AppContext appContext) {
        super(new BorderLayout());
        this.appContext = appContext;
        this.settings = appContext.settingsDao;
        this.lists = appContext.priceListService;
        placeCombo = new MarketCombo(settings, SettingsDao.MARKET_PLACE, MarketPlaces.all(), MarketPlace.JITA,
                () -> showChosen(false));
        browser = new MarketBrowser(lists, appContext.itemIconService, this);
        itemPane = new MarketItemPane(appContext.tableServices, settings, appContext.orderBookService,
                appContext.priceHistoryService, appContext.tradeHubService, this);
        groupPane = new MarketGroupPane(appContext.tableServices, appContext.marketPriceService,
                appContext.marketHistoryService, item -> tree.group(item.groupId()).map(Group::name).orElse(""), this);
        chosen = settings.getOrDefault(SettingsDao.MARKET_SHOWN, "");
        pause.setRepeats(false);
        buildUi();
    }

    private void buildUi() {
        placeCombo.setToolTipText("Whose prices and orders you see: a trade hub's station or a whole region");
        JButton refreshButton = new JButton("Refresh Prices", Icons.REFRESH);
        refreshButton.setToolTipText("Read the prices and the orders again. EVE renews them every 5 minutes");
        refreshButton.addActionListener(e -> refresh());
        JPanel controls = new JPanel(new WrapFlowLayout(0, 4));
        controls.add(OreTermsBar.part("Prices in", placeCombo));
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        actions.add(refreshButton);
        JPanel top = new JPanel(new BorderLayout());
        top.add(controls, BorderLayout.CENTER);
        top.add(actions, BorderLayout.EAST);
        status.setForeground(UiColors.muted());
        status.setBorder(BorderFactory.createEmptyBorder(0, 6, 0, 0));
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 12));
        bar.add(top, BorderLayout.NORTH);
        bar.add(status, BorderLayout.SOUTH);

        shownPart.add(hint, NOTHING);
        shownPart.add(itemPane, ITEM);
        shownPart.add(groupPane, GROUP);
        browser.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 4));
        browser.setMinimumSize(new Dimension(NARROWEST_BROWSER, 0));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, browser, shownPart);
        split.setBorder(BorderFactory.createEmptyBorder());
        DividerMemory.install(split, settings, SettingsDao.MARKET_DIVIDER, BROWSER_WIDTH);
        add(bar, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
        hint.say("Reading what is sold on the market...");
    }

    @Override
    void onFirstShown() {
        BackgroundLoader.load(reading, appContext.marketTreeService::saved, saved -> {
            use(saved);
            download();
        }, "what is sold on the market", failure -> download());
    }

    @Override
    void onShown() {
        if (!tree.isEmpty()) {
            browser.reloadQuickbar();
            showChosen(false);
        }
    }

    @Override
    void onDataUpdated(boolean selected) {
        if (selected) {
            onShown();
        }
    }

    private void refresh() {
        if (tree.isEmpty()) {
            download();
        } else {
            showChosen(true);
        }
    }

    private void download() {
        if (tree.isEmpty()) {
            hint.say("Downloading the list of everything sold on the market. It is needed once a month...");
        }
        BackgroundLoader.load(reading, () -> {
            appContext.marketTreeService.refreshIfStale();
            return appContext.marketTreeService.saved();
        }, newest -> {
            if (newest != tree) {
                use(newest);
            }
        }, "the list of what is sold on the market", failure -> hint.say("The list of what is sold on the market "
                + "couldn't be downloaded - see the log.\nPress Refresh Prices to try again."));
    }

    private void use(MarketTree newTree) {
        if (newTree.isEmpty()) {
            return;
        }
        tree = newTree;
        hint.say(CHOOSE);
        browser.use(newTree);
        chosenEntry().ifPresent(browser::mark);
        if (chosen.equals(QUICKBAR)) {
            browser.openQuickbar();
        }
        showChosen(false);
    }

    private Optional<Entry> chosenEntry() {
        return idIn(ITEM).flatMap(tree::item).map(Entry.class::cast)
                .or(() -> idIn(GROUP).flatMap(tree::group));
    }

    private Optional<Integer> idIn(String kind) {
        String id = chosen.startsWith(kind + ":") ? chosen.substring(kind.length() + 1) : "";
        return id.matches("\\d{1,9}") ? Optional.of(Integer.valueOf(id)) : Optional.empty();
    }

    @Override
    public void show(Entry entry) {
        choose(switch (entry) {
            case Item item -> ITEM + ":" + item.typeId();
            case Group group -> GROUP + ":" + group.id();
        });
        browser.mark(entry);
        pause.restart();
    }

    @Override
    public void showQuickbar() {
        choose(QUICKBAR);
        browser.mark(null);
        showChosen(false);
    }

    @Override
    public void showIn(MarketPlace place) {
        placeCombo.setSelectedItem(place);
    }

    @Override
    public void say(String text) {
        status.setText(text);
    }

    private void choose(String newChosen) {
        chosen = newChosen;
        settings.set(SettingsDao.MARKET_SHOWN, newChosen);
    }

    private void showChosen(boolean again) {
        pause.stop();
        MarketPlace place = placeCombo.place();
        switch (chosenEntry().orElse(null)) {
            case Item item -> {
                cards.show(shownPart, ITEM);
                itemPane.show(item, tree.above(item), place, isKept(item), again);
            }
            case Group group -> {
                cards.show(shownPart, GROUP);
                groupPane.show(new Listing(group.name(), tree.above(group), tree.pictureOf(group),
                        tree.everythingIn(group)), place, again);
            }
            case null -> {
                if (chosen.equals(QUICKBAR)) {
                    cards.show(shownPart, GROUP);
                    groupPane.show(new Listing("Quickbar", List.of(), null, kept()), place, again);
                } else {
                    cards.show(shownPart, NOTHING);
                }
            }
        }
    }

    private List<Item> kept() {
        return lists.own().stream().map(tree::item).flatMap(Optional::stream).toList();
    }

    private boolean isKept(Item item) {
        return lists.own().contains(item.typeId());
    }

    @Override
    public void toggleInQuickbar(Item item) {
        if (isKept(item)) {
            lists.remove(item.typeId());
        } else {
            lists.add(item.typeId());
        }
        browser.reloadQuickbar();
        if (chosen.equals(QUICKBAR)) {
            showChosen(false);
        } else if (idIn(ITEM).filter(shown -> shown == item.typeId()).isPresent()) {
            itemPane.showKept(isKept(item));
        }
    }
}
