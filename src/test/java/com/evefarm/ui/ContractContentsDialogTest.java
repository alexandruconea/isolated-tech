package com.evefarm.ui;

import com.evefarm.esi.EsiException;
import com.evefarm.model.ContractItem;
import com.evefarm.model.ContractItemEntry;
import com.evefarm.model.ContractRow;
import com.evefarm.model.Party;
import com.evefarm.service.ContractService;
import com.evefarm.service.CorporationService;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ContractContentsDialogTest {

    private static final long OWNER = 90_000_001L;
    private static final long CONTRACT = 7;

    private final TableServices tables = SavedMarket.open().tableServices;
    private final ContractService contracts = mock(ContractService.class);
    private final CorporationService corporations = mock(CorporationService.class);
    private ContractContentsDialog dialog;

    private static JPanel items(String title) {
        JScrollPane scroll = new JScrollPane(new JTable(3, 6));
        scroll.setPreferredSize(new Dimension(760, 200));
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(new JLabel(title), BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    @Test
    void theItemsAskedForInReturnStartWhereTheItemsOfTheContractDo() {
        JPanel included = items("Items in this contract");
        included.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel column = ContractContentsDialog.column(included, items("Items asked for in return"), new JLabel(" "));
        column.setSize(column.getPreferredSize());
        column.doLayout();

        assertEquals(760, column.getWidth());
        assertArrayEquals(new int[]{0, 0, 0},
                Arrays.stream(column.getComponents()).mapToInt(Component::getX).toArray());
    }

    private static ContractRow contract(boolean corporation, String title) {
        Party nobody = new Party(null, null, null);
        return new ContractRow(OWNER, "Hauler", CONTRACT, "item_exchange", "outstanding", title, null, 5_000_000.0, 0.0,
                1_250.5, "2026-12-01T10:00:00Z", "2026-12-31T10:00:00Z", null, new Party(1L, "Seller", "character"),
                nobody, nobody, "Jita IV - Moon 4", "Jita IV - Moon 4", corporation);
    }

    private static ContractItem item(String name, long quantity, boolean included, Double unitPrice) {
        return new ContractItem(587, name, null, quantity, included, unitPrice);
    }

    private void open(ContractRow contract) {
        assumeFalse(GraphicsEnvironment.isHeadless());
        dialog = inTheWindow(() -> new ContractContentsDialog(null, tables, contracts, corporations, contract));
    }

    @AfterEach
    void close() {
        if (dialog != null) {
            runInTheWindow(dialog::dispose);
        }
    }

    private void until(String text) throws Exception {
        Parts.until(() -> Parts.texts(dialog).contains(text), () -> Parts.texts(dialog));
    }

    private boolean shows(String title) {
        return inTheWindow(() -> Parts.all(dialog, JLabel.class).stream()
                .filter(label -> title.equals(label.getText())).findFirst().orElseThrow().getParent().isVisible());
    }

    @Test
    void whatIsGivenAndWhatIsAskedForAreListedWithTheirValue() throws Exception {
        when(contracts.listContractItems(OWNER, CONTRACT)).thenReturn(List.of(item("Rifter", 2, true, 400_000.0),
                item("Rifter Blueprint (Blueprint Copy)", 1, true, null), item("Tritanium", 1_000, false, 4.0)));

        open(contract(false, "Frigates"));

        until("Estimated value: 800,000.00 ISK  (1 without a market price)");
        until("Estimated value: 4,000.00 ISK");
        assertEquals("Contract - Frigates", dialog.getTitle());
        assertTrue(shows("Items asked for in return"));
        List<JTable> tables = Parts.all(dialog, JTable.class);
        assertEquals(List.of("Rifter", "Rifter Blueprint (Blueprint Copy)"), Parts.column(tables.getFirst(), "Item"));
        assertEquals(List.of("Tritanium"), Parts.column(tables.getLast(), "Item"));
        List<String> texts = Parts.texts(dialog);
        assertTrue(texts.containsAll(List.of("Character:", "Hauler", "Type:", "Item Exchange", "Price:",
                "5,000,000.00 ISK", "Volume:", "1,250.50 m3", "Issuer:", "Seller", "From:", "Jita IV - Moon 4")),
                texts::toString);
        assertFalse(List.of("To:", "Reward:", "Collateral:", "Assignee:", "Completed:").stream()
                .anyMatch(texts::contains), texts::toString);
    }

    @Test
    void theItemsOfACorporationsContractAreReadForTheCorporation() throws Exception {
        List<ContractItemEntry> saved = List.of(new ContractItemEntry(1, 587, 1, null, true));
        when(corporations.contractItems(OWNER, CONTRACT)).thenReturn(saved);
        when(contracts.priced(saved)).thenReturn(List.of(item("Rifter", 1, true, 400_000.0)));

        open(contract(true, " "));

        until("Estimated value: 400,000.00 ISK");
        assertEquals("Contract - Item Exchange", dialog.getTitle());
        assertTrue(Parts.texts(dialog).contains("Corporation:"));
        assertFalse(shows("Items asked for in return"));
    }

    @Test
    void youAreToldWhyThereAreNoItems() throws Exception {
        when(contracts.listContractItems(OWNER, CONTRACT)).thenReturn(List.of());
        open(contract(false, null));
        until(hint("EVE returned no items for this contract."));
        close();

        when(contracts.listContractItems(OWNER, CONTRACT)).thenReturn(List.of(item("Tritanium", 5, false, 4.0)));
        open(contract(false, null));
        until(hint("Nothing is given."));
        close();

        try (LogLines log = new LogLines(BackgroundLoader.class.getName())) {
            when(contracts.listContractItems(OWNER, CONTRACT)).thenThrow(new EsiException(404, ""));
            open(contract(false, null));
            until(hint("EVE doesn't show the items of this contract any more - it may have expired or been deleted."));
            close();

            doThrow(new EsiException(503, "")).when(contracts).listContractItems(OWNER, CONTRACT);
            open(contract(false, null));
            until(hint("Couldn't load the items from EVE: " + new EsiException(503, "").getMessage()));
            assertEquals(Collections.nCopies(2, "WARNING: Failed to load the items of contract 7"), log.all());
        }
    }

    private static String hint(String text) {
        return "<html><center>" + text + "</center></html>";
    }
}
