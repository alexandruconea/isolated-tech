package com.evefarm.ui.column;

import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.PointedRow;
import com.evefarm.ui.base.Tile;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Sizes;

import javax.swing.AbstractAction;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.border.Border;
import javax.swing.table.TableCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;

import static com.evefarm.ui.scale.Scale.px;

public abstract class CardTable extends JTable {

    public static final int ROW_HEIGHT = 30;
    public static final int CARD_PADDING = 10;
    public static final int INDENT = 22;

    private static final int CELL_PADDING = 4;
    private static final int CHEVRON_SPACE = 30;
    private static final int EDGE = 4;
    private static final String TOGGLE = "openOrCloseCard";

    private final CardTableModel<?> cards;

    public CardTable(CardTableModel<?> cards) {
        super(cards);
        this.cards = cards;
        Clicks.onCards(this, point -> isHead(rowAtPoint(point)) ? rowAtPoint(point) : null, this::toggle);
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                setCursor(isHead(rowAtPoint(e.getPoint())) ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : null);
            }
        });
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), TOGGLE);
        getActionMap().put(TOGGLE, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                int row = getSelectionModel().getLeadSelectionIndex();
                if (row >= 0 && row < getRowCount()) {
                    toggle(row);
                }
            }
        });
    }

    public void showAsCards() {
        Sizes.rows(this, ROW_HEIGHT);
        setShowGrid(false);
        setIntercellSpacing(new Dimension());
    }

    public JButton openAll(String toolTip) {
        return fold("Expand all", Icons.DROPDOWN, toolTip, true);
    }

    public JButton closeAll(String toolTip) {
        return fold("Collapse all", Icons.EXPAND, toolTip, false);
    }

    private JButton fold(String text, Icon icon, String toolTip, boolean open) {
        JButton button = new JButton(text, icon);
        button.setToolTipText(toolTip);
        button.addActionListener(e -> cards.setAllOpen(open));
        return button;
    }

    protected boolean isHead(int row) {
        return row >= 0 && cards.isHead(convertRowIndexToModel(row));
    }

    private boolean isOpen(int row) {
        return cards.isOpen(convertRowIndexToModel(row));
    }

    public String key(int column) {
        return cards.columns().get(convertColumnIndexToModel(column)).key();
    }

    protected int indent(boolean head, int column) {
        return 0;
    }

    protected Color textColor(int row, int column) {
        return getForeground();
    }

    protected void paintHead(Graphics graphics, int row) {
    }

    private void toggle(int row) {
        int head = row;
        while (!isHead(head)) {
            head--;
        }
        int column = Math.max(0, getColumnModel().getSelectionModel().getLeadSelectionIndex());
        cards.toggle(convertRowIndexToModel(head));
        changeSelection(head, column, false, false);
        clearSelection();
        if (isOpen(head)) {
            int room = getParent() instanceof JViewport viewport ? viewport.getHeight() : getHeight();
            int end = head + 1;
            while (end < getRowCount() && !isHead(end) && (end - head) * getRowHeight() < room) {
                end++;
            }
            scrollRectToVisible(new Rectangle(getVisibleRect().x, head * getRowHeight(), 1,
                    Math.min((end - head) * getRowHeight(), room)));
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Rectangle clip = graphics.getClipBounds();
        graphics.setColor(getBackground());
        graphics.fillRect(clip.x, clip.y, clip.width, clip.height);
        int high = getRowHeight();
        int first = clip.y / high;
        int end = Math.min(getRowCount(), Math.ceilDiv(clip.y + clip.height, high));
        paintCards(graphics, first, end);
        paintPointed(graphics, PointedRow.of(this));
        paintPointed(graphics, isFocusOwner() ? getSelectionModel().getLeadSelectionIndex() : -1);
        Graphics cells = graphics.create();
        getUI().paint(cells, this);
        cells.dispose();
        for (int row = first; row < end; row++) {
            if (isHead(row)) {
                paintHead(graphics, row);
                Icon chevron = isOpen(row) ? Icons.DROPDOWN : Icons.EXPAND;
                chevron.paintIcon(this, graphics, getWidth() - px(CARD_PADDING) - chevron.getIconWidth(),
                        row * high + (high - chevron.getIconHeight()) / 2);
            }
        }
    }

    private void paintCards(Graphics graphics, int first, int end) {
        int row = first;
        while (row < end) {
            boolean head = isHead(row);
            int next = row + 1;
            while (next < end && !isHead(next)) {
                next++;
            }
            if (isOpen(row)) {
                boolean goesOn = next == end && next < getRowCount() && !isHead(next);
                int top = row * getRowHeight() + (head ? px(1) : -px(Tile.ARC));
                int bottom = next * getRowHeight() + (goesOn ? px(Tile.ARC) : -px(1));
                Tile.paint(graphics, Tile.opened(this), px(1), top, getWidth() - 2 * px(1), bottom - top);
            }
            row = next;
        }
    }

    private void paintPointed(Graphics graphics, int row) {
        if (row < 0 || row >= getRowCount() || isHead(row) && isOpen(row)) {
            return;
        }
        int side = px(isHead(row) ? 1 : EDGE);
        Tile.paint(graphics, isHead(row) ? Tile.pointed(this) : Tile.pointedInOpened(this), side,
                row * getRowHeight() + px(1), getWidth() - 2 * side, getRowHeight() - 2 * px(1));
    }

    @Override
    public Component prepareRenderer(TableCellRenderer renderer, int row, int column) {
        Component cell = super.prepareRenderer(renderer, row, column);
        if (cell instanceof JLabel label) {
            label.setBorder(padding(isHead(row), column));
            if (!isCellSelected(row, column)) {
                label.setBackground(getBackground());
                label.setForeground(textColor(row, column));
            }
        }
        return cell;
    }

    private Border padding(boolean head, int column) {
        return Borders.empty(0, paddingBefore(column) + indent(head, column), 0, paddingAfter(column));
    }

    Insets titleInsets(Insets own, int column) {
        return new Insets(own.top, px(paddingBefore(column)), own.bottom, px(paddingAfter(column)));
    }

    private static int paddingBefore(int column) {
        return column == 0 ? CARD_PADDING : CELL_PADDING;
    }

    protected int paddingAfter(int column) {
        return column == getColumnCount() - 1 ? CHEVRON_SPACE : CELL_PADDING;
    }

    int widestCell(int column, int mostLines) {
        return widestCell(cards, column, mostLines);
    }

    private <L> int widestCell(CardTableModel<L> model, int column, int mostLines) {
        TableCellRenderer renderer = getCellRenderer(0, column);
        int modelColumn = convertColumnIndexToModel(column);
        return model.lines().stream().limit(mostLines).mapToInt(line -> {
            Component cell = renderer.getTableCellRendererComponent(this,
                    model.columns().get(modelColumn).getter().apply(line), false, false, 0, column);
            if (cell instanceof JLabel label) {
                label.setBorder(padding(model.isHead(line), column));
            }
            return cell.getPreferredSize().width;
        }).max().orElse(0);
    }
}
