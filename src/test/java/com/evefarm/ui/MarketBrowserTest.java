package com.evefarm.ui;

import com.evefarm.model.MarketTreeFixture;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PriceListService;
import com.evefarm.ui.base.Keys;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.base.TileList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import java.awt.Component;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.stream.IntStream;

import static com.evefarm.model.MarketTreeFixture.ASTERO_SKIN;
import static com.evefarm.model.MarketTreeFixture.MARAUDERS;
import static com.evefarm.model.MarketTreeFixture.PYERITE;
import static com.evefarm.model.MarketTreeFixture.PYERITE_ITEM;
import static com.evefarm.model.MarketTreeFixture.RIFTER;
import static com.evefarm.model.MarketTreeFixture.RIFTER_ITEM;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class MarketBrowserTest {

    private static final int NOT_SOLD_ANY_MORE = 12345;

    private final PriceListService lists = mock(PriceListService.class);
    private final MarketActions actions = mock(MarketActions.class);
    private MarketBrowser browser;

    @BeforeEach
    void setUp() {
        when(lists.own()).thenReturn(List.of(PYERITE, NOT_SOLD_ANY_MORE, RIFTER));
        browser = inTheWindow(() -> {
            MarketBrowser made = new MarketBrowser(lists, mock(ItemIconService.class), actions);
            made.use(MarketTreeFixture.tree());
            return made;
        });
    }

    private JTextField search() {
        return Parts.all(browser, JTextField.class).getFirst();
    }

    private MarketTreeList tree() {
        return Parts.all(browser, MarketTreeList.class).getFirst();
    }

    private TileList<?> quickbar() {
        return Parts.all(browser, TileList.class).getFirst();
    }

    private List<Object> kept() {
        return IntStream.range(0, quickbar().getModel().getSize())
                .<Object>mapToObj(quickbar().getModel()::getElementAt).toList();
    }

    private String choices(JPopupMenu menu) {
        return ((JMenuItem) menu.getComponent(0)).getText();
    }

    @Test
    void enterInTheSearchShowsTheFirstOneFound() throws Exception {
        runInTheWindow(() -> search().setText("marau"));
        assertEquals("Marauders", inTheWindow(() -> tree().getModel().getElementAt(0).toString()));

        Keys.press(search(), KeyEvent.VK_ENTER);

        verify(actions).show(MARAUDERS);
        verifyNoMoreInteractions(actions);
    }

    @Test
    void theArrowDownGoesFromTheSearchIntoTheList() throws Exception {
        runInTheWindow(() -> search().setText("rif"));

        Keys.press(search(), KeyEvent.VK_DOWN);

        verify(actions).show(RIFTER_ITEM);
    }

    @Test
    void aButtonNextToTheSearchClosesAllTheGroups() {
        MarketBrowser beforeTheTree = inTheWindow(() ->
                new MarketBrowser(lists, mock(ItemIconService.class), actions));
        assertFalse(Parts.all(beforeTheTree, JButton.class).getFirst().isEnabled());
        JButton close = Parts.all(browser, JButton.class).getFirst();
        assertEquals("Close all the groups you opened", close.getToolTipText());
        assertEquals(search().getParent(), close.getParent());
        assertFalse(close.isEnabled());

        runInTheWindow(() -> browser.mark(RIFTER_ITEM));
        assertTrue(close.isEnabled());
        runInTheWindow(close::doClick);

        assertEquals(2, inTheWindow(() -> tree().getModel().getSize()));
        assertFalse(close.isEnabled());
        verifyNoInteractions(actions);
    }

    @Test
    void theQuickbarHoldsYourListWithoutWhatIsNoLongerSold() {
        assertEquals(List.of(PYERITE_ITEM, RIFTER_ITEM), inTheWindow(this::kept));

        runInTheWindow(() -> quickbar().setSelectedIndex(1));
        verify(actions).show(RIFTER_ITEM);

        Parts.press(browser, "Show All Prices");
        verify(actions).showQuickbar();
        verifyNoMoreInteractions(actions);
    }

    @Test
    void aSkinInTheQuickbarHasAnIcon() {
        when(lists.own()).thenReturn(List.of(ASTERO_SKIN));

        JPanel row = inTheWindow(() -> {
            browser.use(MarketTreeFixture.treeWithSkins());
            return (JPanel) shown(quickbar(), 0);
        });

        JLabel name = Parts.all(row, JLabel.class).getFirst();
        assertEquals("Astero SOE Fire Cell", name.getText());
        assertEquals(ItemIconService.RENDER_SIZE, name.getIcon().getIconWidth());
    }

    private static <T> Component shown(JList<T> list, int index) {
        return list.getCellRenderer().getListCellRendererComponent(list, list.getModel().getElementAt(index), index,
                false, false);
    }

    @Test
    void whatIsShownIsMarkedInBothLists() {
        runInTheWindow(() -> browser.mark(RIFTER_ITEM));
        assertEquals(RIFTER_ITEM, inTheWindow(() -> quickbar().getSelectedValue()));
        assertEquals("Rifter", inTheWindow(() -> tree().getSelectedValue().toString()));

        runInTheWindow(() -> browser.mark(MARAUDERS));
        assertTrue(inTheWindow(() -> quickbar().isSelectionEmpty()));
        assertEquals("Marauders", inTheWindow(() -> tree().getSelectedValue().toString()));
        verifyNoMoreInteractions(actions);
    }

    @Test
    void aChangedQuickbarKeepsTheMark() {
        runInTheWindow(() -> browser.mark(RIFTER_ITEM));
        when(lists.own()).thenReturn(List.of(RIFTER));

        runInTheWindow(browser::reloadQuickbar);

        assertEquals(List.of(RIFTER_ITEM), inTheWindow(this::kept));
        assertEquals(RIFTER_ITEM, inTheWindow(() -> quickbar().getSelectedValue()));
        when(lists.own()).thenReturn(List.of());
        runInTheWindow(browser::reloadQuickbar);
        assertFalse(Parts.button(browser, "Show All Prices").isEnabled());
        verifyNoMoreInteractions(actions);
    }

    @Test
    void theMenuPutsAnItemInTheQuickbarOrTakesItOut() {
        assertEquals("Remove from Quickbar", choices(inTheWindow(() -> browser.menu(RIFTER_ITEM))));

        JPopupMenu menu = inTheWindow(() -> browser.menu(MarketTreeFixture.VARGUR_ITEM));
        assertEquals("Add to Quickbar", choices(menu));
        runInTheWindow(() -> ((JMenuItem) menu.getComponent(0)).doClick());

        verify(actions).toggleInQuickbar(MarketTreeFixture.VARGUR_ITEM);
    }

    @Test
    void theQuickbarCanBeOpenedFromOutside() {
        JTabbedPane tabs = Parts.all(browser, JTabbedPane.class).getFirst();
        assertEquals("Browse", tabs.getTitleAt(tabs.getSelectedIndex()));

        runInTheWindow(browser::openQuickbar);

        assertEquals("Quickbar", tabs.getTitleAt(tabs.getSelectedIndex()));
    }
}
