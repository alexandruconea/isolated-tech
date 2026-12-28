package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.ContractDao;
import com.evefarm.model.ContractEntry;
import com.evefarm.model.ContractRow;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import javax.swing.JTable;
import java.awt.Cursor;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.verify;

class ContractsPanelTest {

    private static final long PILOT = 90_000_001L;

    private final AppContext appContext = SavedMarket.open(ContractsPanelTest::save);
    private final List<Long> opened = new ArrayList<>();
    private JTable table;

    private static void save(Database database) {
        new CharacterDao(database).upsert(PILOT, "Hauler", List.of(), "owner");
        new ContractDao(database).saveForCharacter(PILOT, List.of(contract(1, "item_exchange", "2026-12-01"),
                contract(2, "courier", "2026-12-02")));
    }

    private static ContractEntry contract(long id, String type, String day) {
        return new ContractEntry(id, type, "finished", null, null, 5_000_000.0, null, null, day + "T10:00:00Z",
                "2027-01-01T10:00:00Z", null, false, null, null, null, null, null);
    }

    private void open() throws Exception {
        ContractsPanel panel = inTheWindow(() -> new ContractsPanel(appContext.tableServices,
                appContext.contractService, appContext.corporationService));
        table = panel.table;
        Parts.until(() -> Parts.column(table, "Type").equals(List.of("Courier", "Item Exchange")),
                () -> Parts.column(table, "Type"));
        runInTheWindow(() -> {
            table.setSize(table.getPreferredSize());
            table.doLayout();
        });
    }

    private Rectangle cell(int row, String header) {
        int column = IntStream.range(0, table.getColumnCount())
                .filter(i -> header.equals(table.getColumnName(i))).findFirst().orElseThrow();
        return table.getCellRect(row, column, true);
    }

    private void click(Rectangle place, int clicks) {
        runInTheWindow(() -> {
            try (MockedConstruction<ContractContentsDialog> dialogs = mockConstruction(ContractContentsDialog.class,
                    (dialog, how) -> opened.add(((ContractRow) how.arguments().getLast()).contractId()))) {
                for (int click = 1; click <= clicks; click++) {
                    Mouse.click(table, place, click);
                }
                dialogs.constructed().forEach(dialog -> verify(dialog).setVisible(true));
            }
        });
    }

    @Test
    void aClickOnTheInfoIconOpensWhatIsInTheContract() throws Exception {
        open();

        click(cell(1, "Info"), 1);
        assertEquals(List.of(1L), opened);

        click(cell(0, "Info"), 2);
        assertEquals(List.of(1L, 2L), opened);
    }

    @Test
    void theRestOfTheRowOpensItWithTwoClicks() throws Exception {
        open();

        click(cell(0, "Type"), 1);
        assertEquals(List.of(), opened);

        click(cell(0, "Type"), 2);
        assertEquals(List.of(2L), opened);
    }

    @Test
    void onlyTheInfoIconLooksLikeALink() throws Exception {
        open();

        runInTheWindow(() -> Mouse.move(table, cell(0, "Info")));
        assertEquals("Show what's in this contract", table.getToolTipText());
        assertEquals(Cursor.HAND_CURSOR, table.getCursor().getType());

        runInTheWindow(() -> Mouse.move(table, cell(0, "Type")));
        assertNull(table.getToolTipText());
        assertEquals(Cursor.DEFAULT_CURSOR, table.getCursor().getType());
    }

    @Test
    void theInfoIconStaysFirstWhenTheChosenColumnsAreWithoutIt() throws Exception {
        appContext.tableServices.columns().save("contracts", List.of("type", "status"));

        open();

        assertEquals(List.of("Info", "Type", "Status"), inTheWindow(() -> IntStream.range(0, table.getColumnCount())
                .mapToObj(table::getColumnName).toList()));
    }
}
