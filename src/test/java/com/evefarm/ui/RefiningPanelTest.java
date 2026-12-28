package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RefiningPanelTest {

    private final AppContext context = SavedMarket.open();
    private RefiningPanel page;

    private void open() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            page = new RefiningPanel(context, typeId -> {
            });
            page.onShown();
        });
    }

    private Container tab(int index) {
        return (Container) Parts.all(page, JTabbedPane.class).getFirst().getComponentAt(index);
    }

    private JTable table(int tab, int index) {
        return Parts.all(tab(tab), JTable.class).get(index);
    }

    private void rows(int tab, int index, String header, String... expected) throws Exception {
        Parts.until(() -> Parts.column(table(tab, index), header).equals(List.of(expected)),
                () -> Parts.column(table(tab, index), header) + " " + Parts.texts(tab(tab)));
    }

    @Test
    void theOrePastedLastTimeIsWorkedOutAgain() throws Exception {
        context.settingsDao.set(SettingsDao.REFINING_PILE, "1,000 Veldspar\n200 Scordite\nWarp Core Stabilizer");
        open();

        rows(0, 0, "Ore", "Veldspar", "Scordite");
        assertEquals(List.of("Refine", "Compressed"), Parts.column(table(0, 0), "Best Way"));
        rows(0, 1, "Material", "Tritanium", "Pyerite");
        assertTrue(Parts.texts(tab(0)).contains("Left out: Warp Core Stabilizer"), () -> Parts.texts(page).toString());
        assertTrue(Parts.texts(tab(0)).contains("The best way for each"));
    }

    @Test
    void onlyWhatIsWorthRefiningCanBeCounted() throws Exception {
        context.settingsDao.set(SettingsDao.REFINING_PILE, "1,000 Veldspar\n200 Scordite");
        open();
        rows(0, 1, "Material", "Tritanium", "Pyerite");

        SwingUtilities.invokeAndWait(() -> Parts.button(page, "Only from what is worth refining").doClick());

        rows(0, 1, "Material", "Tritanium");
        assertEquals("true", context.settingsDao.getOrDefault(SettingsDao.REFINING_ONLY_WORTH_IT, ""));
    }

    @Test
    void theOreToBuyForWhatYouNeedIsListed() throws Exception {
        context.settingsDao.set(SettingsDao.REFINING_NEEDS, "36,000 Tritanium\n1 Veldspar");
        context.settingsDao.set(SettingsDao.REFINING_BUY_MATERIALS, "false");
        open();

        rows(1, 0, "Buy", "Compressed Veldspar");
        rows(1, 1, "Material", "Tritanium");
        assertTrue(Parts.texts(tab(1)).contains("Left out: Veldspar"), "only minerals can be needed");
        assertTrue(Parts.texts(tab(1)).contains("You save"));
    }

    @Test
    void theYieldsAreThoseOfTheRefineryChosen() throws Exception {
        open();
        rows(2, 0, "Character", "All skills at V");
        assertEquals(List.of("90.6%"), Parts.column(table(2, 0), "Simple"));
    }
}
