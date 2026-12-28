package com.evefarm.ui;

import com.evefarm.ui.base.Icons;
import com.evefarm.ui.column.TableStyler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.UIManager;
import javax.swing.plaf.basic.ComboPopup;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;

import static com.evefarm.ui.DenkLook.picture;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(DenkLook.class)
class DenkPartsTest {

    private static final int WHITE = 0xFFE8EAEC;

    private static int color(String key) {
        return UIManager.getColor(key).getRGB();
    }

    private static JTable table() {
        JTable table = new JTable(10, 2);
        TableStyler.style(table);
        table.setRowHeight(20);
        return table;
    }

    @Test
    void theChosenRowOfATableIsMarkedAndLightAllAlong() {
        JTable table = table();
        table.changeSelection(2, 1, false, false);
        BufferedImage picture = picture(table, 200, 260);

        assertEquals(WHITE, Icons.accent().getRGB());
        assertEquals(WHITE, picture.getRGB(0, 50));
        assertEquals(WHITE, picture.getRGB(1, 50));
        assertEquals(color("Table.chosenRowBackground"), picture.getRGB(50, 50), "also away from the chosen cell");
        assertEquals(color("Table.background"), picture.getRGB(50, 30));
        assertEquals(color("Table.background"), picture.getRGB(50, 70));
        assertNotEquals(color("Table.chosenRowBackground"), picture.getRGB(150, 50), "the chosen cell stands out");
    }

    @Test
    void aMarkLeavesNoSpotOnTheLineUnderItsRow() {
        JTable table = table();
        table.changeSelection(2, 0, false, false);
        BufferedImage picture = picture(table, 200, 260);

        for (int x : new int[]{0, 1, 100}) {
            assertEquals(color("Table.gridColor"), picture.getRGB(x, 59),
                    "a table draws only the row again when another is chosen, not the line under it");
        }
        assertEquals(WHITE, picture.getRGB(0, 58));
        assertEquals(WHITE, picture.getRGB(0, 40));
    }

    @Test
    void theRowsOfATableAreSetApartByLinesAndNotByStripes() {
        JTable table = table();
        BufferedImage picture = picture(table, 200, 260);

        assertEquals(color("Table.gridColor"), picture.getRGB(100, 19));
        assertEquals(picture.getRGB(100, 10), picture.getRGB(100, 30));
        assertEquals(picture.getRGB(90, 10), picture.getRGB(100, 10), "no line between the columns");
        assertEquals(new Dimension(0, 1), table.getIntercellSpacing());
    }

    @Test
    void theChosenRowsOfAListAreMarkedUnlessTheListIsTurnedOff() {
        JList<String> list = new JList<>(new String[]{"one", "two", "three"});
        list.setFixedCellHeight(20);
        list.setSelectedIndex(1);
        BufferedImage picture = picture(list, 100, 60);
        list.setEnabled(false);
        BufferedImage off = picture(list, 100, 60);

        assertNotEquals(WHITE, picture.getRGB(0, 10));
        assertEquals(WHITE, picture.getRGB(0, 30));
        assertEquals(WHITE, picture.getRGB(1, 30));
        assertNotEquals(WHITE, picture.getRGB(2, 30));
        assertNotEquals(WHITE, picture.getRGB(0, 50));
        assertNotEquals(WHITE, off.getRGB(0, 30));
    }

    @Test
    void theTabsStandInABoxWithOneLineBetweenThem() {
        JTabbedPane tabs = new JTabbedPane();
        for (String name : List.of("Sellers", "Buyers", "History")) {
            tabs.addTab(name, new JPanel());
        }
        BufferedImage picture = picture(tabs, 400, 100);
        int line = color("TabbedPane.boxColor");

        for (int tab = 0; tab < 3; tab++) {
            Rectangle place = tabs.getBoundsAt(tab);
            int middle = place.y + place.height / 2;
            int end = place.x + place.width;
            assertEquals(line, picture.getRGB(place.x + 5, place.y), "above " + tab);
            assertEquals(line, picture.getRGB(end - 1, middle), "right of " + tab);
            assertNotEquals(line, picture.getRGB(end, middle), "only one line after " + tab);
            assertEquals(tab == 0 ? line : picture.getRGB(place.x + 1, middle), picture.getRGB(place.x, middle),
                    "only the first tab has a line of its own at the left");
        }
        Rectangle chosen = tabs.getBoundsAt(0);
        Rectangle other = tabs.getBoundsAt(1);
        assertEquals(WHITE, picture.getRGB(chosen.x + 10, chosen.y + chosen.height - 1));
        assertEquals(line, picture.getRGB(other.x + 10, other.y + other.height - 1));
    }

    @Test
    void theTabsOfAWholePageKeepAwayFromTheEdgeOfTheWindow() {
        JTabbedPane insideAPage = new JTabbedPane();
        JTabbedPane ofAPage = new JTabbedPane();
        TabBox.ofPage(ofAPage);
        for (JTabbedPane tabs : new JTabbedPane[]{insideAPage, ofAPage}) {
            tabs.addTab("Ore", new JPanel());
            picture(tabs, 300, 100);
        }

        assertEquals(0, insideAPage.getBoundsAt(0).x);
        assertTrue(ofAPage.getBoundsAt(0).x > 4 && ofAPage.getBoundsAt(0).y > 4);
    }

    private static TabPanel page() {
        return new TabPanel() {
            @Override
            void onShown() {
            }
        };
    }

    @Test
    void theTabsOnTheBarKeepAwayFromTheEdgeOfTheWindow() {
        MainTabs tabs = new MainTabs(TabPanel::onShown, (page, event) -> {
        });
        tabs.setTabs(List.of(new MainTabs.Tab("Values", Icons.CHART, page()),
                new MainTabs.Tab("Map", Icons.ON_MAP, page())));
        JComponent strip = tabs.strip();
        Dimension size = strip.getPreferredSize();
        BufferedImage picture = picture(strip, size.width, size.height);
        Insets room = strip.getInsets();
        int line = color("TabbedPane.boxColor");
        int second = strip.getComponent(1).getX();
        int middle = size.height / 2;

        assertTrue(room.top > 0 && room.top == room.bottom);
        assertEquals(DenkLook.BEHIND.getRGB(), picture.getRGB(5, room.top - 1));
        assertEquals(line, picture.getRGB(5, room.top));
        assertEquals(line, picture.getRGB(0, middle));
        assertEquals(line, picture.getRGB(second - 1, middle));
        assertNotEquals(line, picture.getRGB(second, middle));
        assertEquals(line, picture.getRGB(size.width - 1, middle));
        assertEquals(WHITE, picture.getRGB(5, size.height - room.bottom - 1));
        assertEquals(line, picture.getRGB(second + 5, size.height - room.bottom - 1));
    }

    @Test
    void theItemUnderTheMouseInADropDownIsMarkedToo() {
        JList<?> list = ((ComboPopup) new JComboBox<>(new String[]{"Jita", "Amarr"}).getUI()
                .getAccessibleChild(null, 0)).getList();
        list.setSelectedIndex(0);
        BufferedImage picture = picture(list, 100, 60);

        assertEquals(WHITE, picture.getRGB(0, 5));
        assertNotEquals(WHITE, picture.getRGB(5, 5));
    }
}
