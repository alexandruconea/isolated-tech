package com.evefarm.ui;

import com.evefarm.model.MarketTree;
import com.evefarm.model.MarketTree.Entry;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PriceListService;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.InlineCompletion;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.PointedRow;
import com.evefarm.ui.base.TileList;
import com.evefarm.util.Completions;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Optional;
import java.util.function.Function;

final class MarketBrowser extends JPanel {

    private final transient PriceListService lists;
    private final transient MarketActions actions;
    private final MarketTreeList treeList;
    private final transient EmptyHint treeHint;
    private final JTextField searchField = new JTextField();
    private final JButton closeButton = new JButton(Icons.COLLAPSE);
    private final DefaultListModel<Item> quickbar = new DefaultListModel<>();
    private final TileList<Item> quickbarList;
    private final JButton allButton = new JButton("Show All Prices", Icons.CHART);
    private final JTabbedPane tabs = new JTabbedPane();
    private transient MarketTree tree = MarketTree.EMPTY;
    private transient Entry marked;
    private boolean marking;

    MarketBrowser(PriceListService lists, ItemIconService icons, MarketActions actions) {
        super(new BorderLayout());
        this.lists = lists;
        this.actions = actions;
        treeList = new MarketTreeList(icons, actions::show);
        treeHint = EmptyHint.in(treeList);
        quickbarList = TileList.of(quickbar, item -> new TileList.Look(
                icons.liveImage(EveImage.item(item.typeId()), ItemIconService.RENDER_SIZE), item.name()));
        buildUi();
    }

    private void buildUi() {
        Inputs.search(searchField, "Search the market");
        searchField.setToolTipText("The name of an item or of a group, or a few letters of it");
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                treeList.search(searchField.getText());
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                treeList.search(searchField.getText());
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                treeList.search(searchField.getText());
            }
        });
        InlineCompletion.install(searchField, InlineCompletion.Use.SEARCH,
                typed -> Completions.ofSearch(typed, treeList.foundNames()));
        searchField.addActionListener(e -> treeList.chooseFirst());
        searchField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), "toTheList");
        searchField.getActionMap().put("toTheList", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                treeList.enter();
            }
        });
        showMenuOn(treeList, point -> treeList.entryAt(point) instanceof Item item ? item : null);
        closeButton.setToolTipText("Close all the groups you opened");
        closeButton.getAccessibleContext().setAccessibleName("Close All Groups");
        closeButton.setFocusable(false);
        closeButton.setEnabled(false);
        closeButton.addActionListener(e -> treeList.closeAll());
        treeList.addPropertyChangeListener("model", e -> closeButton.setEnabled(treeList.hasOpenGroups()));
        JPanel searchRow = new JPanel(new BorderLayout(4, 0));
        searchRow.add(searchField, BorderLayout.CENTER);
        searchRow.add(closeButton, BorderLayout.EAST);
        JPanel browse = new JPanel(new BorderLayout(0, 6));
        browse.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        browse.add(searchRow, BorderLayout.NORTH);
        browse.add(new JScrollPane(treeList), BorderLayout.CENTER);

        EmptyHint.in(quickbarList, "Nothing here yet.\nRight-click an item to keep it in the Quickbar.");
        quickbarList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        quickbarList.addListSelectionListener(e -> {
            if (!marking && !e.getValueIsAdjusting() && quickbarList.getSelectedValue() != null) {
                actions.show(quickbarList.getSelectedValue());
            }
        });
        showMenuOn(quickbarList, point -> PointedRow.thingAt(quickbarList, point));
        allButton.setToolTipText("The prices of everything in the Quickbar, in one table");
        allButton.addActionListener(e -> actions.showQuickbar());
        JPanel kept = new JPanel(new BorderLayout(0, 6));
        kept.setBorder(BorderFactory.createEmptyBorder(6, 0, 0, 0));
        kept.add(new JScrollPane(quickbarList), BorderLayout.CENTER);
        kept.add(allButton, BorderLayout.SOUTH);

        tabs.addTab("Browse", browse);
        tabs.addTab("Quickbar", null, kept, "The items you keep at hand. It's the same list as Your List in Price "
                + "History");
        add(tabs, BorderLayout.CENTER);
    }

    private void showMenuOn(JList<?> list, Function<Point, Item> itemAt) {
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                showMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                showMenu(e);
            }

            private void showMenu(MouseEvent e) {
                Item item = e.isPopupTrigger() ? itemAt.apply(e.getPoint()) : null;
                if (item != null) {
                    menu(item).show(list, e.getX(), e.getY());
                }
            }
        });
    }

    JPopupMenu menu(Item item) {
        boolean kept = lists.own().contains(item.typeId());
        JMenuItem toggle = new JMenuItem(kept ? "Remove from Quickbar" : "Add to Quickbar",
                kept ? Icons.REMOVE : Icons.MAIN);
        toggle.addActionListener(e -> actions.toggleInQuickbar(item));
        JPopupMenu menu = new JPopupMenu();
        menu.add(toggle);
        return menu;
    }

    void openQuickbar() {
        tabs.setSelectedIndex(1);
    }

    void use(MarketTree newTree) {
        tree = newTree;
        treeList.use(newTree);
        treeHint.say("Nothing on the market is called that.");
        reloadQuickbar();
    }

    void reloadQuickbar() {
        quickbar.clear();
        lists.own().stream().map(tree::item).flatMap(Optional::stream).forEach(quickbar::addElement);
        allButton.setEnabled(!quickbar.isEmpty());
        markInQuickbar();
    }

    void mark(Entry entry) {
        marked = entry;
        treeList.mark(entry);
        markInQuickbar();
    }

    private void markInQuickbar() {
        marking = true;
        int index = marked instanceof Item item ? quickbar.indexOf(item) : -1;
        if (index < 0) {
            quickbarList.clearSelection();
        } else {
            quickbarList.setSelectedIndex(index);
        }
        marking = false;
    }
}
