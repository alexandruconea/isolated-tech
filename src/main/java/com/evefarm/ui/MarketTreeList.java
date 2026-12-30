package com.evefarm.ui;

import com.evefarm.model.MarketTree;
import com.evefarm.model.MarketTree.Entry;
import com.evefarm.model.MarketTree.Group;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.service.ItemIconService;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.PointedRow;
import com.evefarm.ui.base.Tile;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Scale;
import com.evefarm.util.Text;

import javax.swing.AbstractAction;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

import static com.evefarm.ui.scale.Scale.px;

final class MarketTreeList extends JList<MarketTreeList.Line> {

    record Line(Entry entry, int depth, String detail) {

        @Override
        public String toString() {
            return entry.name();
        }
    }

    private static final int LETTERS = 2;
    private static final int GROUPS_FOUND = 5;
    private static final int ITEMS_FOUND = 100;
    static final int ROW_HEIGHT = ItemIconService.RENDER_SIZE + 6;

    private final transient ItemIconService icons;
    private final transient Consumer<Entry> onChosen;
    private final Set<Integer> opened = new HashSet<>();
    private final Set<Integer> openedInSearch = new HashSet<>();
    private final Row row = new Row();
    private transient MarketTree tree = MarketTree.EMPTY;
    private String search = "";
    private transient Entry chosen;

    MarketTreeList(ItemIconService icons, Consumer<Entry> onChosen) {
        this.icons = icons;
        this.onChosen = onChosen;
        setCellRenderer(row);
        Scale.follow(this, "rows", () -> setFixedCellHeight(px(ROW_HEIGHT)));
        setFixedCellWidth(1);
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                choose();
            }
        });
        Clicks.onCards(this, this::groupAt, group -> setOpen(group, !isOpen(group)));
        PointedRow.install(this);
        onKey(KeyEvent.VK_RIGHT, this::stepIn);
        onKey(KeyEvent.VK_LEFT, this::stepOut);
        onKey(KeyEvent.VK_SPACE, this::toggle);
        onKey(KeyEvent.VK_ENTER, this::toggle);
    }

    private void onKey(int key, Consumer<Line> action) {
        String name = "MarketTreeList." + key;
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), name);
        getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (getSelectedValue() != null) {
                    action.accept(getSelectedValue());
                }
            }
        });
    }

    private void stepIn(Line line) {
        if (line.entry() instanceof Group group) {
            if (isOpen(group)) {
                select(getSelectedIndex() + 1);
            } else {
                setOpen(group, true);
            }
        }
    }

    private void stepOut(Line line) {
        if (line.entry() instanceof Group group && isOpen(group)) {
            setOpen(group, false);
        } else if (line.depth() > 0) {
            int at = getSelectedIndex();
            select(IntStream.iterate(at, i -> i - 1).filter(i -> lineAt(i).depth() < line.depth()).findFirst()
                    .orElse(at));
        }
    }

    private void toggle(Line line) {
        if (line.entry() instanceof Group group) {
            setOpen(group, !isOpen(group));
        }
    }

    private void select(int index) {
        setSelectedIndex(index);
        ensureIndexIsVisible(index);
    }

    private void choose() {
        Line line = getSelectedValue();
        if (line != null && !line.entry().equals(chosen)) {
            chosen = line.entry();
            onChosen.accept(chosen);
        }
    }

    void use(MarketTree newTree) {
        tree = newTree;
        rebuild();
    }

    void mark(Entry entry) {
        if (Objects.equals(entry, chosen)) {
            return;
        }
        chosen = entry;
        rebuild();
        showChosen();
    }

    private void showChosen() {
        if (chosen != null && !isSearching()
                && opened.addAll(tree.above(chosen).stream().map(Group::id).toList())) {
            rebuild();
        }
        Rectangle place = isSelectionEmpty() ? null : getCellBounds(getSelectedIndex(), getSelectedIndex());
        if (place != null && !getVisibleRect().contains(place)) {
            place.grow(0, Math.max(0, (getVisibleRect().height - place.height) / 2));
            scrollRectToVisible(place);
        }
    }

    void search(String text) {
        String wanted = text.strip();
        if (wanted.equals(search)) {
            return;
        }
        search = wanted;
        openedInSearch.clear();
        rebuild();
        if (isSearching()) {
            scrollRectToVisible(new Rectangle(0, 0, 1, 1));
        } else {
            showChosen();
        }
    }

    boolean isSearching() {
        return search.length() >= LETTERS;
    }

    void chooseFirst() {
        if (isSearching() && getModel().getSize() > 0) {
            select(rowWhere(index -> lineAt(index).entry() instanceof Item item
                    && item.name().equalsIgnoreCase(search)).orElse(0));
        }
    }

    void enter() {
        requestFocusInWindow();
        if (isSelectionEmpty() && getModel().getSize() > 0) {
            select(0);
        }
    }

    List<String> foundNames() {
        return isSearching() ? IntStream.range(0, getModel().getSize()).mapToObj(index -> lineAt(index).toString())
                .toList() : List.of();
    }

    Entry entryAt(Point point) {
        Line line = PointedRow.thingAt(this, point);
        return line == null ? null : line.entry();
    }

    private Group groupAt(Point point) {
        return entryAt(point) instanceof Group group ? group : null;
    }

    private Line lineAt(int index) {
        return getModel().getElementAt(index);
    }

    private OptionalInt rowWhere(IntPredicate wanted) {
        return IntStream.range(0, getModel().getSize()).filter(wanted).findFirst();
    }

    boolean hasOpenGroups() {
        return IntStream.range(0, getModel().getSize()).anyMatch(index -> lineAt(index).depth() > 0);
    }

    void closeAll() {
        openedNow().clear();
        rebuild();
        scrollRectToVisible(new Rectangle(0, 0, 1, 1));
    }

    private Set<Integer> openedNow() {
        return isSearching() ? openedInSearch : opened;
    }

    private boolean isOpen(Group group) {
        return openedNow().contains(group.id());
    }

    private void setOpen(Group group, boolean open) {
        if (open) {
            openedNow().add(group.id());
        } else {
            openedNow().remove(group.id());
        }
        rebuild();
        rowWhere(index -> lineAt(index).entry().equals(group)).ifPresent(this::showWithItsContent);
    }

    private void showWithItsContent(int index) {
        int depth = lineAt(index).depth();
        int last = index;
        while (last + 1 < getModel().getSize() && lineAt(last + 1).depth() > depth) {
            last++;
        }
        scrollRectToVisible(getCellBounds(index, last));
    }

    private void rebuild() {
        List<Line> lines = new ArrayList<>();
        if (isSearching()) {
            tree.findGroups(search, GROUPS_FOUND).forEach(group -> add(lines, group, 0));
            tree.findItems(search, ITEMS_FOUND).forEach(item -> add(lines, item, 0));
        } else {
            tree.topGroups().forEach(group -> add(lines, group, 0));
        }
        setListData(lines.toArray(Line[]::new));
        rowWhere(index -> lineAt(index).entry().equals(chosen)).ifPresent(this::setSelectedIndex);
    }

    private void add(List<Line> lines, Entry entry, int depth) {
        lines.add(new Line(entry, depth, isSearching() && depth == 0 ? holder(entry)
                : entry instanceof Group group ? Text.count(tree.size(group)) : ""));
        if (entry instanceof Group group && isOpen(group)) {
            tree.groupsIn(group).forEach(inside -> add(lines, inside, depth + 1));
            tree.itemsIn(group).forEach(item -> add(lines, item, depth + 1));
        }
    }

    private String holder(Entry entry) {
        List<Group> above = tree.above(entry);
        return GroupPath.text(above.subList(Math.max(0, above.size() - 2), above.size()));
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        int index = PointedRow.at(this, event.getPoint());
        if (index < 0) {
            return null;
        }
        Line line = lineAt(index);
        row.getListCellRendererComponent(this, line, index, false, false);
        row.setSize(getWidth(), getFixedCellHeight());
        row.doLayout();
        List<Group> above = tree.above(line.entry());
        return !row.isCut() ? null : above.isEmpty() ? line.toString() : line + "\n" + GroupPath.text(above);
    }

    private final class Row extends JPanel implements ListCellRenderer<Line> {

        private static final int SIDE = 6;
        private static final int INDENT = 14;
        private static final int GAP = 6;

        private final JLabel arrow = new JLabel();
        private final JLabel name = new JLabel();
        private final JLabel detail = new JLabel("", SwingConstants.RIGHT);
        private Color tile;
        private int depth;

        private Row() {
            super(null);
            setOpaque(false);
            name.setIconTextGap(GAP);
            for (JLabel label : List.of(arrow, name, detail)) {
                label.putClientProperty("html.disable", Boolean.TRUE);
                add(label);
            }
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Line> list, Line line, int index,
                                                      boolean selected, boolean focused) {
            depth = line.depth();
            tile = selected ? Tile.chosen(list) : index == PointedRow.of(list) ? Tile.pointed(list) : null;
            arrow.setIcon(!(line.entry() instanceof Group group) ? null
                    : isOpen(group) ? Icons.DROPDOWN : Icons.EXPAND);
            name.setIcon(EveEntity.sold(line.entry(), tree).icon(icons, ItemIconService.RENDER_SIZE));
            name.setText(line.toString());
            name.setForeground(list.getForeground());
            detail.setText(line.detail());
            detail.setForeground(UiColors.muted());
            invalidate();
            return this;
        }

        @Override
        public void doLayout() {
            int side = px(SIDE);
            int left = side + px(depth * INDENT);
            int arrowWidth = Icons.EXPAND.getIconWidth();
            arrow.setBounds(left, 0, arrowWidth, getHeight());
            left += arrowWidth + px(GAP / 2);
            int room = Math.max(0, getWidth() - side - left);
            int nameWidth = Math.min(room, name.getPreferredSize().width);
            name.setBounds(left, 0, nameWidth, getHeight());
            int detailLeft = left + nameWidth + px(GAP);
            detail.setBounds(detailLeft, 0, Math.max(0, getWidth() - side - detailLeft), getHeight());
        }

        private boolean isCut() {
            return name.getWidth() < name.getPreferredSize().width
                    || detail.getWidth() < detail.getPreferredSize().width;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            if (tile != null) {
                Tile.paint(graphics, tile, 0, px(1), getWidth(), getHeight() - 2 * px(1));
            }
        }
    }
}
