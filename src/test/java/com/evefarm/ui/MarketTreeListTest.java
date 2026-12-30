package com.evefarm.ui;

import com.evefarm.model.MarketTree;
import com.evefarm.model.MarketTree.Entry;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.model.MarketTreeFixture;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import java.awt.Color;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static com.evefarm.model.MarketTreeFixture.ASTERO_SKIN_ITEM;
import static com.evefarm.model.MarketTreeFixture.FRIGATES;
import static com.evefarm.model.MarketTreeFixture.MARAUDERS;
import static com.evefarm.model.MarketTreeFixture.MATERIALS;
import static com.evefarm.model.MarketTreeFixture.MINERALS;
import static com.evefarm.model.MarketTreeFixture.MINMATAR_FRIGATES;
import static com.evefarm.model.MarketTreeFixture.NOTHING_SOLD;
import static com.evefarm.model.MarketTreeFixture.PYERITE_ITEM;
import static com.evefarm.model.MarketTreeFixture.RIFTER;
import static com.evefarm.model.MarketTreeFixture.RIFTER_ITEM;
import static com.evefarm.model.MarketTreeFixture.SHIPS;
import static com.evefarm.model.MarketTreeFixture.SLASHER_ITEM;
import static com.evefarm.model.MarketTreeFixture.VARGUR_ITEM;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MarketTreeListTest {

    private final ItemIconService icons = mock(ItemIconService.class);
    private final List<Entry> chosen = new ArrayList<>();
    private MarketTreeList list;

    @BeforeEach
    void setUp() {
        runInTheWindow(() -> {
            list = new MarketTreeList(icons, chosen::add);
            list.use(MarketTreeFixture.tree());
            list.setSize(300, 400);
        });
    }

    private List<String> lines() {
        return IntStream.range(0, list.getModel().getSize()).mapToObj(row -> list.getModel().getElementAt(row))
                .map(line -> "-".repeat(line.depth()) + line).toList();
    }

    private int rowOf(String name) {
        return lines().stream().map(line -> line.replace("-", "")).toList().indexOf(name);
    }

    private void click(String name) {
        int row = rowOf(name);
        list.setSelectedIndex(row);
        Mouse.click(list, list.getCellBounds(row, row), 1);
    }

    private void press(int key) {
        Object action = list.getInputMap().get(KeyStroke.getKeyStroke(key, 0));
        list.getActionMap().get(action).actionPerformed(new ActionEvent(list, ActionEvent.ACTION_PERFORMED, ""));
    }

    private List<JLabel> labels(String name) {
        int row = rowOf(name);
        Container shown = (Container) list.getCellRenderer().getListCellRendererComponent(list,
                list.getModel().getElementAt(row), row, false, false);
        return Arrays.stream(shown.getComponents()).map(JLabel.class::cast).toList();
    }

    private List<String> texts(String name) {
        return labels(name).stream().map(JLabel::getText).filter(text -> !text.isEmpty()).toList();
    }

    private Icon picture(String name) {
        return labels(name).stream().filter(label -> name.equals(label.getText())).findFirst().orElseThrow()
                .getIcon();
    }

    private List<Integer> placeOf(String name) {
        return inTheWindow(() -> {
            List<JLabel> labels = labels(name);
            Container row = labels.getFirst().getParent();
            row.setSize(list.getWidth(), list.getFixedCellHeight());
            row.doLayout();
            return List.of(list.getFixedCellHeight(), labels.get(0).getX(), labels.get(1).getX());
        });
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void itsRowsAreTwiceAsLargeInAnAppThatIs() {
        Scale.drawnElsewhere(list);
        runInTheWindow(() -> click("Ships"));
        List<Integer> before = placeOf("Frigates");

        ScaledLook.scale(200);
        assertEquals(before.stream().map(place -> 2 * place).toList(), placeOf("Frigates"));
        ScaledLook.scale(100);
        assertEquals(before, placeOf("Frigates"));
    }

    @Test
    void aClickOpensAGroupInItsPlaceAndAnotherOneClosesIt() {
        runInTheWindow(() -> {
            assertEquals(List.of("Materials", "Ships"), lines());

            click("Ships");
            click("Marauders");
            assertEquals(List.of("Materials", "Ships", "-Frigates", "-Marauders", "--Vargur"), lines());

            click("Ships");
            assertEquals(List.of("Materials", "Ships"), lines());
            assertEquals(List.of(SHIPS, MARAUDERS, SHIPS), chosen);
        });
    }

    @Test
    void aGroupTellsHowMuchIsInItAndAnItemOnlyItsName() {
        runInTheWindow(() -> {
            assertEquals(List.of("Ships", "3"), texts("Ships"));

            list.mark(RIFTER_ITEM);
            assertEquals(List.of("Minmatar", "2"), texts("Minmatar"));
            assertEquals(List.of("Rifter"), texts("Rifter"));
        });
    }

    @Test
    void theSkinsHaveAnIconBecauseEveHasNoPicturesOfThem() {
        Icon ofEve = Swatch.dot(Color.RED);
        when(icons.liveImage(any(), anyInt())).thenReturn(ofEve);
        runInTheWindow(() -> {
            list.use(MarketTreeFixture.treeWithSkins());
            list.mark(ASTERO_SKIN_ITEM);
            for (String name : List.of("Ship SKINs", "Small Ships", "Pirate Faction", "Astero SOE Fire Cell")) {
                assertEquals(ItemIconService.RENDER_SIZE, picture(name).getIconHeight(), name);
                assertNotEquals(ofEve, picture(name), name);
            }
            verifyNoInteractions(icons);

            assertEquals(ofEve, picture("Ships"));
            verify(icons).liveImage(EveImage.item(RIFTER), ItemIconService.RENDER_SIZE);
        });
    }

    @Test
    void theArrowKeysWalkInAndOutOfTheGroups() {
        runInTheWindow(() -> {
            list.setSelectedIndex(rowOf("Ships"));
            press(KeyEvent.VK_RIGHT);
            assertEquals(List.of("Materials", "Ships", "-Frigates", "-Marauders"), lines());
            assertEquals("Ships", list.getSelectedValue().toString());
            press(KeyEvent.VK_RIGHT);
            assertEquals("Frigates", list.getSelectedValue().toString());

            list.mark(SLASHER_ITEM);
            press(KeyEvent.VK_RIGHT);
            assertEquals("Slasher", list.getSelectedValue().toString());
            press(KeyEvent.VK_LEFT);
            assertEquals("Minmatar", list.getSelectedValue().toString());
            press(KeyEvent.VK_LEFT);
            assertEquals(-1, rowOf("Slasher"));
            press(KeyEvent.VK_LEFT);
            assertEquals("Frigates", list.getSelectedValue().toString());

            press(KeyEvent.VK_ENTER);
            assertEquals(-1, rowOf("Minmatar"));
            press(KeyEvent.VK_SPACE);
            assertEquals(List.of("Materials", "Ships", "-Frigates", "--Minmatar", "-Marauders"), lines());
        });
    }

    @Test
    void whatYouTypeIsFoundWithItsPlaceTheGroupsFirst() {
        runInTheWindow(() -> {
            list.search("r");
            assertEquals(List.of("Materials", "Ships"), lines());

            list.search(" ri ");
            assertEquals(List.of("Frigates", "Materials", "Rifter", "Pyerite", "Tritanium"), lines());
            assertEquals(List.of("Rifter", "Frigates > Minmatar"), texts("Rifter"));
            assertEquals(List.of("Frigates", "Ships"), texts("Frigates"));

            list.search("rifters");
            assertEquals(List.of(), lines());
        });
    }

    @Test
    void aGroupThatWasFoundOpensThereAndIsClosedForTheNextWords() {
        runInTheWindow(() -> {
            list.search("frigate");
            click("Frigates");
            click("Minmatar");
            assertEquals(List.of("Frigates", "-Minmatar", "--Rifter", "--Slasher"), lines());
            assertEquals(List.of("Minmatar", "2"), texts("Minmatar"));

            list.search("frigat");
            assertEquals(List.of("Frigates"), lines());

            list.search("");
            assertEquals(List.of("Materials", "Ships", "-Frigates", "--Minmatar", "-Marauders"), lines());
        });
    }

    @Test
    void theFirstOneFoundIsChosenUnlessAnItemHasExactlyThatName() {
        MarketTree.Group plex = new MarketTree.Group(1, null, "PLEX");
        MarketTree.Item item = new MarketTree.Item(44992, 1, "PLEX", 0);
        MarketTree.Item vault = new MarketTree.Item(2, 1, "PLEX Vault", 1);
        runInTheWindow(() -> {
            list.use(new MarketTree(List.of(plex), List.of(vault, item)));
            list.chooseFirst();
            assertEquals(List.of(), chosen);

            list.search("plex");
            list.chooseFirst();
            list.search("plex v");
            list.chooseFirst();
            list.search("ple");
            list.chooseFirst();
            list.search("nothing");
            list.chooseFirst();
        });

        assertEquals(List.of(item, vault, plex), chosen);
    }

    @Test
    void whatIsShownIsMarkedInItsPlaceWithoutBeingChosenAgain() {
        runInTheWindow(() -> {
            list.mark(VARGUR_ITEM);
            assertEquals(List.of("Materials", "Ships", "-Frigates", "-Marauders", "--Vargur"), lines());
            assertEquals("Vargur", list.getSelectedValue().toString());

            list.mark(null);
            assertTrue(list.isSelectionEmpty());
            assertEquals(List.of(), chosen);

            list.setSelectedIndex(rowOf("Vargur"));
            list.setSelectedIndex(rowOf("Vargur"));
            assertEquals(List.of(VARGUR_ITEM), chosen);
        });
    }

    @Test
    void whatWasChosenInASearchIsFoundInItsPlaceAfterIt() {
        runInTheWindow(() -> {
            list.search("slash");
            list.setSelectedIndex(0);
            list.search("slashe");
            assertEquals("Slasher", list.getSelectedValue().toString());

            list.search("");
            assertEquals("Slasher", list.getSelectedValue().toString());
            assertEquals(List.of("Materials", "Ships", "-Frigates", "--Minmatar", "---Rifter", "---Slasher",
                    "-Marauders"), lines());
            assertEquals(List.of(SLASHER_ITEM), chosen);
        });
    }

    @Test
    void goingDownFromTheSearchChoosesTheFirstLineOnce() {
        runInTheWindow(() -> {
            list.search("ma");
            list.enter();
            list.setSelectedIndex(1);
            list.enter();

            assertEquals(List.of(MARAUDERS, MarketTreeFixture.MATERIALS), chosen);
            assertEquals(List.of("Marauders", "Materials", "Minmatar"), list.foundNames());
            list.search("");
            assertEquals(List.of(), list.foundNames());
        });
    }

    @Test
    void aNameThatDoesNotFitIsToldWithItsPlace() {
        runInTheWindow(() -> {
            list.mark(RIFTER_ITEM);
            assertNull(list.getToolTipText(Mouse.moving(list, list.getCellBounds(4, 4))));

            list.setSize(80, 400);
            assertEquals("Rifter\nShips > Frigates > Minmatar",
                    list.getToolTipText(Mouse.moving(list, list.getCellBounds(4, 4))));
            assertEquals("Materials", list.getToolTipText(Mouse.moving(list, list.getCellBounds(0, 0))));
            assertNull(list.getToolTipText(Mouse.moving(list, Mouse.at(10, 390))));
        });
    }

    @Test
    void theLineAtAPointIsKnownAndNothingBelowTheLastOne() {
        runInTheWindow(() -> {
            assertEquals(SHIPS, list.entryAt(new Point(20, MarketTreeList.ROW_HEIGHT + 3)));
            assertNull(list.entryAt(new Point(20, 390)));
        });
    }

    @Test
    void theChosenOneIsBroughtToTheMiddleOnlyWhenItIsOutOfSight() {
        runInTheWindow(() -> {
            list.mark(VARGUR_ITEM);
            list.mark(RIFTER_ITEM);
            JScrollPane scroll = new JScrollPane(list);
            scroll.setSize(300, 3 * MarketTreeList.ROW_HEIGHT + 10);
            Parts.layOut(scroll);
            scroll.getViewport().setViewPosition(new Point(0, 0));

            list.mark(SHIPS);
            assertEquals(0, scroll.getViewport().getViewPosition().y);

            list.mark(RIFTER_ITEM);
            assertEquals(list.getCellBounds(rowOf("Rifter"), rowOf("Rifter")).getCenterY(),
                    list.getVisibleRect().getCenterY(), 2);
        });
    }

    @Test
    void aNewListKeepsWhatIsOpenAndChosen() {
        runInTheWindow(() -> {
            list.mark(RIFTER_ITEM);
            list.use(MarketTreeFixture.tree());

            assertEquals("Rifter", list.getSelectedValue().toString());
            assertEquals(List.of(), chosen);
            assertTrue(lines().containsAll(List.of("-" + FRIGATES.name(), "--" + MINMATAR_FRIGATES.name())));
        });
    }

    @Test
    void whatWasFoundIsShownFromTheTop() {
        runInTheWindow(() -> {
            inAWindowOf(5, manyMinerals());
            click("Minerals");
            list.scrollRectToVisible(list.getCellBounds(40, 40));
            assertTrue(list.getVisibleRect().contains(list.getCellBounds(40, 40)));

            list.search("mineral");
            assertEquals(0, list.getVisibleRect().y);
        });
    }

    @Test
    void aGroupThatIsOpenedShowsItsContent() {
        runInTheWindow(() -> {
            inAWindowOf(5, new MarketTree(List.of(MATERIALS, MINERALS, SHIPS, MARAUDERS, FRIGATES, NOTHING_SOLD),
                    List.of(PYERITE_ITEM, VARGUR_ITEM, new Item(1, FRIGATES.id(), "Test Frigate", 1),
                            new Item(2, NOTHING_SOLD.id(), "Test Item", 1))));
            click("Ships");
            click("Marauders");
            assertEquals(List.of("Materials", "Nothing Sold", "Ships", "-Frigates", "-Marauders", "--Vargur"),
                    lines());
            assertTrue(list.getVisibleRect().contains(list.getCellBounds(5, 5)));

            list.use(new MarketTree(List.of(MATERIALS, MINERALS), manyMinerals().itemsIn(MINERALS)));
            click("Materials");
            click("Minerals");
            assertEquals(MarketTreeList.ROW_HEIGHT, list.getVisibleRect().y, "a long group starts at the top");
        });
    }

    @Test
    void allTheGroupsCloseAtOnceAlsoTheOnesInsideThem() {
        runInTheWindow(() -> {
            assertFalse(list.hasOpenGroups());
            list.mark(RIFTER_ITEM);
            click("Ships");
            assertFalse(list.hasOpenGroups());
            click("Ships");
            click("Materials");
            assertTrue(list.hasOpenGroups());

            list.closeAll();
            assertEquals(List.of("Materials", "Ships"), lines());
            assertFalse(list.hasOpenGroups());

            click("Ships");
            assertEquals(List.of("Materials", "Ships", "-Frigates", "-Marauders"), lines());
        });
    }

    @Test
    void closingTheGroupsChoosesNothingAndTheListStartsFromTheTop() {
        runInTheWindow(() -> {
            inAWindowOf(1, MarketTreeFixture.tree());
            list.mark(RIFTER_ITEM);
            assertNotEquals(0, list.getVisibleRect().y);

            list.closeAll();

            assertTrue(list.isSelectionEmpty());
            assertEquals(List.of(), chosen);
            assertEquals(0, list.getVisibleRect().y);
            list.mark(VARGUR_ITEM);
            assertEquals(List.of("Materials", "Ships", "-Frigates", "-Marauders", "--Vargur"), lines());
        });
    }

    @Test
    void whileYouSearchOnlyTheGroupsFoundAreClosed() {
        runInTheWindow(() -> {
            click("Materials");
            list.search("frigate");
            assertFalse(list.hasOpenGroups());
            click("Frigates");
            assertTrue(list.hasOpenGroups());

            list.closeAll();
            assertEquals(List.of("Frigates"), lines());

            list.search("");
            assertEquals(List.of("Materials", "-Minerals", "Ships", "-Frigates", "-Marauders"), lines());
        });
    }

    private void inAWindowOf(int rows, MarketTree tree) {
        list.use(tree);
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(null);
        scroll.setSize(300, rows * MarketTreeList.ROW_HEIGHT);
        Parts.layOut(scroll);
        list.setSize(300, 60 * MarketTreeList.ROW_HEIGHT);
    }

    private static MarketTree manyMinerals() {
        return new MarketTree(List.of(MINERALS), IntStream.rangeClosed(1, 50)
                .mapToObj(typeId -> new Item(typeId, MINERALS.id(), "Mineral " + typeId, 1)).toList());
    }
}
