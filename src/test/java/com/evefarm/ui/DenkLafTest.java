package com.evefarm.ui;

import com.evefarm.ui.base.Tile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.evefarm.ui.DenkLook.brightness;
import static com.evefarm.ui.DenkLook.hardToRead;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(DenkLook.class)
class DenkLafTest {

    @Test
    void theThemeHasALetterOfItsOwnWithDigitsOfOneWidth() {
        Font font = new JLabel().getFont();
        assertEquals(DenkLaf.FONT, font.getFamily());

        for (int style : new int[]{Font.PLAIN, Font.BOLD}) {
            FontMetrics metrics = new JLabel().getFontMetrics(font.deriveFont(style));
            assertEquals(1, "0123456789".chars().map(metrics::charWidth).distinct().count(),
                    "columns of amounts line up only when every digit is as wide as the others");
        }
        assertEquals(DenkLaf.FONT + " Bold", font.deriveFont(Font.BOLD).getFontName(), "bold has a letter of its own");
    }

    @Test
    void listsTablesAndTabsHaveTheirLookFromTheTheme() {
        assertInstanceOf(DenkListUI.class, new JList<>().getUI());
        assertInstanceOf(DenkTabbedPaneUI.class, new JTabbedPane().getUI());
        assertInstanceOf(DenkTableUI.class, new JTable().getUI());
    }

    @Test
    void nothingTheAppShowsIsRounderThanTheThemeAllows() {
        Set<String> neverShown = Set.of("TabbedPane.cardTabArc", "ToolBar.hoverButtonGroupArc");
        Set<String> corners = UIManager.getLookAndFeelDefaults().keySet().stream().map(Object::toString)
                .filter(key -> key.endsWith(".arc") || key.endsWith("Arc") || key.endsWith("CornerRadius"))
                .filter(key -> !key.startsWith("ScrollBar.") && UIManager.getInt(key) > largestArc())
                .collect(Collectors.toCollection(TreeSet::new));
        corners.removeAll(neverShown);

        assertEquals(Set.of(), corners);
    }

    private static int largestArc() {
        return UIManager.getInt("Component.largestArc");
    }

    @Test
    void theThemeIsAllGreysExceptForWhatWarnsOrLinks() {
        List<String> colorful = UIManager.getLookAndFeelDefaults().keySet().stream().map(Object::toString)
                .filter(key -> Stream.of("Panel.", "Table.", "TableHeader.", "List.", "Button.", "ToggleButton.",
                        "TabbedPane.", "TextField.", "ComboBox.", "MenuItem.", "PopupMenu.", "TitlePane.", "MenuBar.",
                        "CheckBox.", "ToolTip.", "ProgressBar.", "Slider.", "Map.", "Tile.").anyMatch(key::startsWith))
                .filter(key -> UIManager.get(key) instanceof Color color && isColorful(color))
                .sorted().toList();

        assertEquals(List.of("Table.sortIconColor", "TitlePane.closeHoverBackground",
                "TitlePane.closePressedBackground"), colorful);
    }

    private static boolean isColorful(Color color) {
        int most = Math.max(color.getRed(), Math.max(color.getGreen(), color.getBlue()));
        int least = Math.min(color.getRed(), Math.min(color.getGreen(), color.getBlue()));
        return most - least > 12;
    }

    @Test
    void aChosenTileIsNotLighterThanAChosenRow() {
        assertEquals(UIManager.getColor("Tile.chosenBackground"), Tile.chosen(new JLabel()));
        assertEquals(UIManager.getColor("List.selectionBackground"), Tile.chosen(new JLabel()));
    }

    @Test
    void theMapIsDarkerThanTheWindow() {
        Color map = StarMapColors.ofTheme().background();

        assertEquals(UIManager.getColor("Map.background"), map);
        assertTrue(brightness(map) < brightness(UIManager.getColor("Panel.background")));
    }

    @Test
    void everyTextStandsOutFromItsGround() {
        assertEquals(List.of(), hardToRead(Map.ofEntries(
                Map.entry("Label.foreground", "Panel.background"),
                Map.entry("Label.disabledForeground", "Panel.background"),
                Map.entry("Table.foreground", "Table.chosenRowBackground"),
                Map.entry("Table.selectionForeground", "Table.selectionBackground"),
                Map.entry("Table.selectionInactiveForeground", "Table.selectionInactiveBackground"),
                Map.entry("TableHeader.foreground", "TableHeader.background"),
                Map.entry("Button.foreground", "Button.pressedBackground"),
                Map.entry("Button.default.foreground", "Button.default.pressedBackground"),
                Map.entry("ToggleButton.selectedForeground", "ToggleButton.selectedBackground"),
                Map.entry("TextField.foreground", "TextField.background"),
                Map.entry("TextField.placeholderForeground", "TextField.background"),
                Map.entry("ComboBox.foreground", "ComboBox.background"),
                Map.entry("ComboBox.selectionForeground", "ComboBox.selectionBackground"),
                Map.entry("List.foreground", "Tile.chosenBackground"),
                Map.entry("List.selectionForeground", "List.selectionBackground"),
                Map.entry("Menu.foreground", "MenuBar.background"),
                Map.entry("MenuItem.foreground", "PopupMenu.background"),
                Map.entry("MenuItem.acceleratorForeground", "PopupMenu.background"),
                Map.entry("MenuItem.selectionForeground", "MenuItem.selectionBackground"),
                Map.entry("TabbedPane.foreground", "TabbedPane.hoverColor"),
                Map.entry("TabbedPane.selectedForeground", "TabbedPane.selectedBackground"),
                Map.entry("TitlePane.foreground", "TitlePane.background"),
                Map.entry("TitlePane.inactiveForeground", "TitlePane.inactiveBackground"),
                Map.entry("ToolTip.foreground", "ToolTip.background"),
                Map.entry("Hyperlink.linkColor", "Panel.background"),
                Map.entry("Actions.Red", "Table.background"),
                Map.entry("Actions.Green", "Table.background"),
                Map.entry("Actions.Yellow", "Table.background"))));
    }
}
