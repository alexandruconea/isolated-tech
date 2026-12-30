package com.evefarm.ui.scale;

import com.evefarm.ui.base.Parts;
import com.evefarm.ui.base.WrapFlowLayout;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.plaf.UIResource;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.evefarm.ui.scale.ScaledLook.scale;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

@ExtendWith(ScaledLook.class)
class RenewalTest {

    private Window window;

    @AfterEach
    void close() {
        if (window != null) {
            runInTheWindow(window::dispose);
        }
    }

    private static <T extends JComponent> T shown(T part) {
        JPanel page = new JPanel(new BorderLayout());
        page.add(part);
        Scale.drawnElsewhere(page);
        return part;
    }

    private static float letters(JComponent part) {
        return part.getFont().getSize2D();
    }

    @Test
    void everyPartIsShownWithLargerLetters() {
        JMenuItem inside = new JMenuItem("Copy");
        JPopupMenu popup = new JPopupMenu();
        popup.add(inside);
        JLabel label = shown(new JLabel("Text"));
        label.setComponentPopupMenu(popup);
        JMenu menu = shown(new JMenu("File"));
        JMenuItem entry = menu.add("Exit");
        DefaultListCellRenderer row = new DefaultListCellRenderer();
        JList<String> list = shown(new JList<>(new String[]{"One"}));
        list.setCellRenderer(row);
        DefaultListCellRenderer choice = new DefaultListCellRenderer();
        JComboBox<String> combo = shown(new JComboBox<>(new String[]{"One"}));
        combo.setRenderer(choice);
        List<JComponent> all = List.of(label, inside, menu, entry, list, row, combo, choice);
        List<Float> before = all.stream().map(RenewalTest::letters).toList();

        scale(200);
        assertTrue(all.stream().allMatch(part -> letters(part) > before.get(all.indexOf(part)) * 1.8),
                () -> all.stream().map(RenewalTest::letters).toList() + " after " + before);
        scale(100);
        assertEquals(before, all.stream().map(RenewalTest::letters).toList());
    }

    // the look puts its own color in place of one it gave to something else
    private static Color ofTheLook(String key) {
        Color color = UIManager.getColor(key);
        assertInstanceOf(UIResource.class, color);
        return color;
    }

    @Test
    void whatDrawsTheRowsOfAListKeepsItsColors() {
        Color muted = ofTheLook("Label.disabledForeground");
        DefaultListCellRenderer row = new DefaultListCellRenderer();
        row.setForeground(muted);
        shown(new JList<>(new String[]{"One"})).setCellRenderer(row);
        DefaultListCellRenderer choice = new DefaultListCellRenderer();
        choice.setForeground(muted);
        shown(new JComboBox<>(new String[]{"One"})).setRenderer(choice);

        scale(150);
        assertEquals(muted, row.getForeground());
        assertEquals(muted, choice.getForeground());
    }

    @Test
    void theRowsOfATableDoNotTakeTheColorOfTheOneDrawnLast() {
        JTable table = shown(new JTable(2, 1));
        table.setDefaultRenderer(Object.class, Scale.drawnElsewhere(new DefaultTableCellRenderer()));
        table.setSelectionForeground(Color.RED);
        table.selectAll();
        table.setSize(100, 100);
        table.paint(new BufferedImage(100, 100, BufferedImage.TYPE_INT_RGB).createGraphics());
        TableCellRenderer cell = table.getDefaultRenderer(Object.class);
        assertEquals(Color.RED, ((Component) cell).getForeground());

        scale(150);
        assertEquals(table.getForeground(),
                cell.getTableCellRendererComponent(table, "", false, false, 0, 0).getForeground());
    }

    @Test
    void colorsAndBordersChosenByHandStay() {
        Border border = BorderFactory.createEmptyBorder();
        JTextField field = shown(new JTextField("Jita"));
        field.setForeground(Color.RED);
        field.setBackground(Color.BLUE);
        field.setBorder(border);
        JScrollPane pane = shown(new JScrollPane());
        pane.setBorder(null);
        JLabel muted = shown(new JLabel("Nothing"));
        muted.setForeground(ofTheLook("Label.disabledForeground"));
        muted.setBackground(ofTheLook("Table.background"));

        scale(150);
        assertEquals(List.of(ofTheLook("Label.disabledForeground"), ofTheLook("Table.background")),
                List.of(muted.getForeground(), muted.getBackground()));
        assertEquals(List.of(Color.RED, Color.BLUE), List.of(field.getForeground(), field.getBackground()));
        assertSame(border, field.getBorder());
        assertEquals(null, pane.getBorder());
    }

    @Test
    void whatIsTypedAndSelectedStays() {
        JTextField field = shown(new JTextField("Amarr VIII"));
        field.setHorizontalAlignment(SwingConstants.RIGHT);
        field.select(2, 7);
        JComboBox<String> combo = shown(new JComboBox<>(new String[]{"Jita", "Amarr"}));
        combo.setEditable(true);
        ((JTextField) combo.getEditor().getEditorComponent()).setText("Dodi");
        JTextField number = ((JSpinner.DefaultEditor) shown(new JSpinner()).getEditor()).getTextField();
        number.setHorizontalAlignment(SwingConstants.CENTER);

        scale(150);
        assertEquals(SwingConstants.CENTER, number.getHorizontalAlignment());
        assertEquals("arr V", field.getSelectedText());
        assertEquals(7, field.getCaretPosition());
        assertEquals(SwingConstants.RIGHT, field.getHorizontalAlignment());
        assertEquals("Dodi", combo.getEditor().getItem());
        assertEquals("Jita", combo.getSelectedItem());
    }

    @Test
    void whatListsAndTextsHoldStaysInThem() {
        JLabel hint = new JLabel("Nothing here yet");
        JTextArea area = shown(new JTextArea());
        area.setLayout(new BorderLayout());
        area.add(hint);
        JList<String> list = shown(new JList<>());
        BorderLayout layout = new BorderLayout();
        list.setLayout(layout);

        scale(150);
        assertSame(area, hint.getParent());
        assertSame(layout, list.getLayout());
    }

    @Test
    void aTextThatWrapsAsksForTheWidthItWouldHave() {
        JTextArea area = shown(new JTextArea("Words that need more than one line"));
        area.setLineWrap(true);
        area.setSize(120, 60);

        scale(200);
        assertEquals(240, area.getPreferredSize().width);
        scale(100);
        assertEquals(120, area.getPreferredSize().width);
    }

    @Test
    void aTableKeepsItsLinesAndWhatIsBeingTypedInIt() {
        JTable table = shown(new JTable(2, 2));
        table.setShowGrid(false);
        table.setShowHorizontalLines(true);
        table.setIntercellSpacing(new Dimension(2, 0));
        runInTheWindow(() -> {
            table.editCellAt(1, 1);
            ((JTextField) table.getEditorComponent()).setText("12");
        });

        scale(150);
        assertTrue(table.getShowHorizontalLines());
        assertFalse(table.getShowVerticalLines());
        assertEquals(new Dimension(2, 0), table.getIntercellSpacing());
        assertFalse(table.isEditing());
        assertEquals("12", table.getValueAt(1, 1));
    }

    @Test
    void aNumberThatIsNotOneYetIsNotKeptInATable() {
        JTable table = shown(new JTable(new Object[][]{{5}}, new Object[]{"Runs"}) {
            @Override
            public Class<?> getColumnClass(int column) {
                return Integer.class;
            }
        });
        table.setIntercellSpacing(new Dimension(3, 3));
        runInTheWindow(() -> {
            table.editCellAt(0, 0);
            ((JTextField) table.getEditorComponent()).setText("5x");
        });

        scale(150);
        assertFalse(table.isEditing());
        assertEquals(5, table.getValueAt(0, 0));
    }

    @Test
    void theNumbersOfASliderHaveRoom() {
        JSlider slider = shown(new JSlider(0, 100));
        slider.setLabelTable(new Hashtable<>(Map.of(0, new JLabel("now"), 100, new JLabel("+14d"))));
        slider.setPaintLabels(true);
        int before = slider.getPreferredSize().height;

        scale(200);
        assertEquals(2.0 * before, slider.getPreferredSize().height, 8);
        scale(100);
        assertEquals(before, slider.getPreferredSize().height);
    }

    @ParameterizedTest
    @CsvSource({"500, 500, 742, 742, as large as what is in it", "560, 500, 742, 840, larger than that",
            "505, 500, 780, 780, but not large enough now", "400, 500, 742, 600, smaller"})
    void aWindowGrowsWithWhatIsInIt(int was, int needed, int needsNow, int wanted, String how) {
        assertEquals(wanted, Renewal.length(was, needed, needsNow, 1.5), how);
    }

    @ParameterizedTest
    @CsvSource({"200, 1000, 1500, 400, 300", "600, 1000, 1500, 400, 900", "600, 1000, 1500, 700, 800",
            "600, 1000, 300, 400, 0", "0, 0, 900, 400, 0"})
    void whatWasScrolledToStaysInView(int place, int length, int newLength, int shown, int wanted) {
        assertEquals(wanted, Renewal.moved(place, length, newLength, shown));
    }

    private void open(Window opened, JComponent content, Dimension size) {
        window = opened;
        runInTheWindow(() -> {
            if (opened instanceof JDialog dialog) {
                dialog.setContentPane(content);
            } else if (opened instanceof JFrame frame) {
                frame.setContentPane(content);
            }
            opened.pack();
            if (size != null) {
                opened.setSize(size);
                opened.validate();
            }
        });
    }

    // the frame stays as it is while everything in it grows, and it is wider on Windows
    private static JDialog withoutFrame() {
        JDialog dialog = new JDialog();
        dialog.setUndecorated(true);
        return dialog;
    }

    private Dimension size() {
        return inTheWindow(window::getSize);
    }

    @Test
    void aWindowKeepsItsProportionsAndComesBackToItsSize() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JPanel content = new JPanel();
        Sizes.prefer(content, 300, 200);
        open(new JDialog(), content, new Dimension(500, 400));

        scale(150);
        assertEquals(new Dimension(750, 600), size());
        scale(125);
        assertEquals(new Dimension(625, 500), size());
        scale(100);
        assertEquals(new Dimension(500, 400), size());

        runInTheWindow(() -> window.setSize(502, 406));
        IntStream.of(110, 125, 150, 175).forEach(ScaledLook::scale);
        Sizes.prefer(content, 900, 700);
        scale(100);
        assertEquals(new Dimension(502, 406), size(), "whatever is in it now");
    }

    @Test
    void aWindowThatFitsWhatIsInItStillDoes() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JPanel content = new JPanel(new BorderLayout());
        content.add(new JLabel("As wide as this text, and wider than the least that Windows allows"));
        open(new JDialog(), content, null);
        Dimension before = size();

        scale(150);
        assertEquals(inTheWindow(window::getPreferredSize), size());
        assertTrue(size().width > before.width);
        scale(100);
        assertEquals(before, size());
    }

    @Test
    void theMainWindowGrowsOnlyAsFarAsItHasTo() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JFrame frame = inTheWindow(JFrame::new);
        inTheWindow(() -> {
            Sizes.least(frame, 400, 300);
            return null;
        });
        open(frame, new JPanel(), new Dimension(500, 500));
        Rectangle screen = Screens.of(frame);
        Rectangle grown = inTheWindow(() -> {
            frame.setLocation(screen.x + screen.width - 500, screen.y);
            Renewal.to(1.5f);
            return frame.getBounds();
        });
        assertEquals(new Rectangle(screen.x + screen.width - 600, screen.y, 600, 500), grown);
        scale(100);
        assertEquals(new Dimension(500, 500), size());

        scale(150);
        runInTheWindow(() -> frame.setSize(700, 480));
        scale(100);
        assertEquals(new Dimension(700, 480), size(), "the user made it that large");
    }

    @Test
    void buttonsBesideATitleStayOnOneLineWhereTheWindowDoesNotGrow() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JPanel buttons = new JPanel(new WrapFlowLayout(6, 4));
        List<JButton> all = Stream.of("Copy", "Save", "Edit").map(JButton::new).toList();
        all.forEach(buttons::add);
        JPanel page = new JPanel(new BorderLayout());
        page.add(new JLabel("A title"), BorderLayout.CENTER);
        page.add(buttons, BorderLayout.EAST);
        open(inTheWindow(JFrame::new), page, new Dimension(700, 200));

        scale(200);
        assertEquals(new Dimension(700, 200), size());
        assertEquals(1, all.stream().map(JButton::getY).distinct().count());
    }

    @Test
    void aMaximizedWindowIsLeftWhereItIs() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        List<Rectangle> places = new ArrayList<>();
        JFrame frame = inTheWindow(() -> new JFrame() {
            @Override
            public int getExtendedState() {
                return MAXIMIZED_BOTH;
            }

            @Override
            public void setBounds(int x, int y, int width, int height) {
                places.add(new Rectangle(x, y, width, height));
                super.setBounds(x, y, width, height);
            }
        });
        open(frame, new JPanel(), new Dimension(500, 500));
        runInTheWindow(() -> frame.setBounds(-8, -8, 600, 400));
        places.clear();

        scale(150);
        assertEquals(List.of(), places);
    }

    @Test
    void whenTheWindowDoesNotGrowTheSideThatDoesNotStretchKeepsItsPart() {
        JSplitPane split = shown(new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JPanel(), new JPanel()));
        split.setResizeWeight(1);
        split.setSize(600, 300);
        split.setDividerLocation(400);

        scale(150);
        assertEquals(300, split.getDividerLocation());
        scale(100);
        assertEquals(400, split.getDividerLocation());
    }

    @Test
    void aDividerThatWasNeverShownGrowsWithTheApp() {
        JSplitPane split = shown(new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JPanel(), new JPanel()));
        split.setDividerLocation(320);

        scale(150);
        assertEquals(480, split.getDividerLocation());
        scale(100);
        assertEquals(320, split.getDividerLocation());
    }

    @Test
    void theSameScaleAgainChangesNothing() {
        AtomicInteger looks = new AtomicInteger();
        shown(new JLabel() {
            @Override
            public void updateUI() {
                looks.incrementAndGet();
                super.updateUI();
            }
        });
        int before = looks.get();

        scale(100);
        assertEquals(before, looks.get());
        scale(110);
        assertEquals(before + 1, looks.get());
    }

    @Test
    void aTextStaysScrolledWhereItWasAndNotWhereItsCursorIs() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JTextArea area = new JTextArea("Line\n".repeat(200));
        JScrollPane pane = new JScrollPane(area);
        open(new JDialog(), pane, new Dimension(300, 200));
        runInTheWindow(() -> area.setCaretPosition(area.getDocument().getLength()));
        runInTheWindow(() -> pane.getViewport().setViewPosition(new Point(0, 400)));
        int height = area.getHeight();

        scale(200);
        assertEquals(400.0 * area.getHeight() / height, inTheWindow(() -> pane.getViewport().getViewPosition()).y, 1);
    }

    @Test
    void aDividerAndWhatIsScrolledToComeBackToTheirPlaces() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JTable table = new JTable(200, 2);
        Sizes.rows(table, 20);
        JScrollPane rows = new JScrollPane(table);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JPanel(), rows);
        open(withoutFrame(), split, new Dimension(600, 400));
        runInTheWindow(() -> {
            split.setResizeWeight(0.5);
            split.setDividerLocation(211);
            split.validate();
            rows.getViewport().setViewPosition(new Point(0, 1000));
        });

        scale(150);
        assertEquals(317, split.getDividerLocation());
        assertEquals(new Point(0, 1500), inTheWindow(() -> rows.getViewport().getViewPosition()));
        scale(200);
        scale(100);
        assertEquals(211, split.getDividerLocation());
        assertEquals(new Point(0, 1000), inTheWindow(() -> rows.getViewport().getViewPosition()));
    }

    @Test
    void anOpenMenuOfTheMenuBarIsClosedAtOnce() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JFrame frame = inTheWindow(JFrame::new);
        JMenu file = new JMenu("File");
        file.add("Exit");
        JMenuBar bar = new JMenuBar();
        bar.add(file);
        frame.setJMenuBar(bar);
        open(frame, new JPanel(), new Dimension(300, 200));
        runInTheWindow(() -> frame.setVisible(true));
        runInTheWindow(() -> {
            MenuSelectionManager menus = MenuSelectionManager.defaultManager();
            menus.setSelectedPath(new MenuElement[]{bar, file, file.getPopupMenu()});
            assertTrue(file.isPopupMenuVisible());
            Renewal.to(1.5f);
            assertFalse(file.isPopupMenuVisible());
            assertEquals(0, menus.getSelectedPath().length);
        });
    }

    @Test
    void anOpenMenuIsClosed() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JLabel label = new JLabel("Right-click");
        open(inTheWindow(JFrame::new), label, new Dimension(300, 200));
        JPopupMenu menu = new JPopupMenu();
        menu.add("Copy");
        runInTheWindow(() -> {
            window.setVisible(true);
            menu.show(label, 5, 5);
        });

        scale(150);
        assertFalse(menu.isVisible());
        assertEquals(List.of(), Stream.of(Window.getWindows()).filter(Window::isShowing)
                .flatMap(shown -> Parts.all(shown, JPopupMenu.class).stream()).toList());
    }
}
