package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.model.LpOfferRow;
import com.evefarm.model.LpPurchase;
import com.evefarm.model.LpStorePayment;
import com.evefarm.model.NpcCorporationRow;
import com.evefarm.model.SellingFees;
import com.evefarm.service.LoyaltyPointService;
import com.evefarm.service.LpOfferPricingService;
import com.evefarm.service.LpPurchaseService;
import com.evefarm.service.LpPurchaseService.Candidate;
import com.evefarm.service.LpPurchaseService.Lot;
import com.evefarm.service.LpPurchaseService.PendingPayment;
import com.evefarm.service.SellingFeesService;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.stubbing.Answer;

import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LpWindowsTest {

    private static final long PILOT = 2_124_165_849L;
    private static final long CALDARI_NAVY = 1_000_035L;
    private static final SellingFees FEES = new SellingFees("Malpais Legate", 0.03375, 0.01);
    private static final LpOfferRow OFFER = offer(1, "Golem Blueprint");
    private static final LpPurchase PURCHASE = purchase(7, "Golem");

    private final CountDownLatch answered = new CountDownLatch(1);
    private final List<Consumer<LpPurchase>> opened = new CopyOnWriteArrayList<>();
    private final List<Object> told = new CopyOnWriteArrayList<>();
    private volatile List<Lot> lots = List.of(new Lot(PURCHASE, 0, 0, 0.04, 2e8, 1.9e8, 3.0));
    private volatile List<PendingPayment> payments = List.of(payment(1), payment(2));
    private volatile Supplier<SellingFees> fees = () -> FEES;
    private AppContext context;
    private LpPurchaseService purchases;

    private static LpOfferRow offer(long offerId, String name) {
        return new LpOfferRow(offerId, 28_711, name, "Blueprint", 1, 100_000, 5e7, 0, "", List.of(), 0.0, "",
                List.of(), 0.0, null, null, 1_500.0, null, null, null, 28_710, 1, null, null, null);
    }

    private static LpPurchase purchase(long purchaseId, String name) {
        return new LpPurchase(purchaseId, PILOT, "Malpais Legate", CALDARI_NAVY, "Caldari Navy", 1, 28_710, name, 1,
                1, 100_000, 5e7, 0, 1_500.0, Instant.parse("2026-10-01T12:00:00Z"), null, 0, null);
    }

    private static PendingPayment payment(long entryId) {
        return new PendingPayment(new LpStorePayment(PILOT, entryId, Instant.parse("2026-10-01T12:00:00Z"), 5e7,
                CALDARI_NAVY), "Malpais Legate", "Caldari Navy", List.of(new Candidate(OFFER, 1, 0, 0, 0)));
    }

    @BeforeEach
    void setUp() {
        try (MockedConstruction<LpPurchaseService> services = mockConstruction(LpPurchaseService.class,
                (service, call) -> {
                    when(service.lots()).thenAnswer(asked -> lots);
                    when(service.pendingPayments()).thenAnswer(asked -> payments);
                    when(service.purchaseFrom(any(), anyInt(), anyLong(), anyLong(), any(), any(), any()))
                            .thenAnswer(later(PURCHASE));
                });
             MockedConstruction<SellingFeesService> ignoredFees = mockConstruction(SellingFeesService.class,
                     (service, call) -> when(service.sellerFees()).thenAnswer(asked -> fees.get()));
             MockedConstruction<LoyaltyPointService> ignored = mockConstruction(LoyaltyPointService.class,
                     (service, call) -> when(service.listAllNpcCorporations()).thenReturn(List.of(
                             new NpcCorporationRow(CALDARI_NAVY, "Caldari Navy"))));
             MockedConstruction<LpOfferPricingService> ignoredOffers = mockConstruction(LpOfferPricingService.class,
                     (service, call) -> when(service.listPricedOffers(CALDARI_NAVY)).thenReturn(List.of(OFFER)))) {
            context = SavedMarket.open(database -> new CharacterDao(database).upsert(PILOT, "Malpais Legate",
                    List.of(), "owner"));
            purchases = services.constructed().getFirst();
        }
    }

    @AfterEach
    void answer() {
        answered.countDown();
        BackgroundSaver.finish();
    }

    private <T> Answer<T> later(T result) {
        return call -> onceAnswered(result);
    }

    private <T> T onceAnswered(T result) {
        try {
            assertTrue(answered.await(20, TimeUnit.SECONDS), "it is answered");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return result;
    }

    private MockedConstruction<LpPurchaseDialog> windows() {
        return mockConstruction(LpPurchaseDialog.class, (window, call) -> {
            @SuppressWarnings("unchecked")
            Consumer<LpPurchase> onSave = (Consumer<LpPurchase>) call.arguments().get(3);
            opened.add(onSave);
        });
    }

    private void afterEverythingBefore(Runnable then) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        BackgroundLoader.loadToOpen(null, "", () -> 1, one -> {
            then.run();
            done.countDown();
        }, "nothing");
        assertTrue(done.await(5, TimeUnit.SECONDS));
    }

    private static JTable table(Container page) {
        return Parts.all(page, JTable.class).getFirst();
    }

    private LpStorePanel store() throws Exception {
        LpStorePanel page = inTheWindow(() -> new LpStorePanel(context));
        Parts.until(() -> Parts.all(page, JComboBox.class).stream()
                .anyMatch(combo -> "Caldari Navy".equals(combo.getSelectedItem())), () -> Parts.texts(page));
        inTheWindow(() -> {
            Parts.button(page, "Show Offers").doClick();
            return null;
        });
        Parts.until(() -> table(page).getRowCount() == 1, () -> Parts.texts(page));
        return page;
    }

    private LpPaymentsDialog payments(AtomicInteger changes) throws Exception {
        LpPaymentsDialog dialog = inTheWindow(() -> {
            LpPaymentsDialog made = new LpPaymentsDialog(null, context.tableServices, context.lpPurchaseService,
                    changes::incrementAndGet);
            made.pack();
            return made;
        });
        Parts.until(() -> table(dialog).getRowCount() == 2, () -> Parts.texts(dialog));
        return dialog;
    }

    @Test
    void corporationsThatCouldNotBeReadCanBeAskedForAgain() throws Exception {
        List<NpcCorporationRow> corporations = context.loyaltyPointService.listAllNpcCorporations();
        CountDownLatch eveAnswers = new CountDownLatch(1);
        when(context.loyaltyPointService.listAllNpcCorporations()).thenAnswer(call -> {
            eveAnswers.await(5, TimeUnit.SECONDS);
            throw new IllegalStateException("EVE is down");
        }).thenReturn(corporations);
        LpStorePanel page = inTheWindow(() -> new LpStorePanel(context));
        Parts.until(() -> says(page, "Reading the corporations from EVE..."), () -> Parts.texts(page));

        try (LogLines ignored = new LogLines(LpStorePanel.class.getName())) {
            eveAnswers.countDown();
            Parts.until(() -> says(page, "Click Show Offers to try again."), () -> Parts.texts(page));
        }
        inTheWindow(() -> {
            Parts.button(page, "Show Offers").doClick();
            return null;
        });

        Parts.until(() -> says(page, "Choose a corporation above and click Show Offers."), () -> Parts.texts(page));
        assertTrue(Parts.all(page, JComboBox.class).stream()
                .anyMatch(combo -> "Caldari Navy".equals(combo.getSelectedItem())));
    }

    private static boolean says(Container page, String text) {
        return String.join("|", Parts.texts(page)).contains(text);
    }

    @Test
    void anOfferIsRecordedWithoutMakingTheWindowWaitForEveOrForTheDatabase() throws Exception {
        doAnswer(later(null)).when(purchases).record(PURCHASE);
        LpStorePanel page = store();
        MockedConstruction<LpPurchaseDialog> windows = inTheWindow(() -> {
            MockedConstruction<LpPurchaseDialog> made = windows();
            table(page).setRowSelectionInterval(0, 0);
            Parts.button(page, "Record Purchase...").doClick();
            Parts.button(page, "Record Purchase...").doClick();
            return made;
        });
        assertEquals(List.of(), opened, "EVE hasn't answered yet");

        answered.countDown();
        Parts.until(() -> !opened.isEmpty(), () -> Parts.texts(page));
        afterEverythingBefore(windows::close);
        assertEquals(1, opened.size(), "two clicks open one window");
        inTheWindow(() -> {
            opened.getFirst().accept(PURCHASE);
            return null;
        });

        Parts.until(() -> Parts.texts(page).contains("Recorded 1 x Golem Blueprint - see the Purchases tab"),
                () -> Parts.texts(page));
        verify(purchases).record(PURCHASE);
    }

    @Test
    void theSellingFeesAreReadInTheBackground() throws Exception {
        LpStorePanel page = store();
        fees = () -> onceAnswered(new SellingFees("Malpais Legate", 0.02, 0.01));

        inTheWindow(() -> {
            page.onShown();
            return null;
        });
        assertTrue(Parts.texts(page).contains("Net columns: Malpais Legate, sales tax 3.375%, broker fee 1%"));
        answered.countDown();

        Parts.until(() -> Parts.texts(page).contains("Net columns: Malpais Legate, sales tax 2%, broker fee 1%"),
                () -> Parts.texts(page));
    }

    @Test
    void aPurchaseIsChangedAndDeletedWithoutMakingTheWindowWait() throws Exception {
        doAnswer(later(null)).when(purchases).update(any());
        LpPurchasesPanel page = inTheWindow(() -> {
            LpPurchasesPanel made = new LpPurchasesPanel(context.tableServices, context.lpPurchaseService);
            made.onShown();
            return made;
        });
        JTable table = Parts.all(page, JTable.class).get(1);
        Parts.until(() -> table.getRowCount() == 1, () -> Parts.texts(page));

        inTheWindow(() -> {
            try (MockedConstruction<LpPurchaseDialog> ignored = windows();
                 MockedStatic<JOptionPane> dialogs = mockStatic(JOptionPane.class)) {
                dialogs.when(() -> JOptionPane.showConfirmDialog(any(), any(), any(), anyInt()))
                        .thenReturn(JOptionPane.OK_OPTION);
                table.setRowSelectionInterval(0, 0);
                Parts.button(page, "Edit...").doClick();
                opened.getFirst().accept(purchase(7, "Golem of mine"));
                Parts.button(page, "Delete").doClick();
            }
            return null;
        });
        lots = List.of();
        answered.countDown();

        Parts.until(() -> table.getRowCount() == 0, () -> Parts.texts(page));
        verify(purchases).update(purchase(7, "Golem of mine"));
        verify(purchases).delete(7);
    }

    @Test
    void anIgnoredPaymentLeavesTheListAtOnceAndComesBackWhenThatCannotBeSaved() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        doAnswer(later(null)).when(purchases).ignorePayment(1);
        doThrow(new IllegalStateException("the disk is full")).when(purchases).ignorePayment(2);
        AtomicInteger changes = new AtomicInteger();
        LpPaymentsDialog dialog = payments(changes);

        try (LogLines log = new LogLines(BackgroundSaver.class.getName())) {
            MockedStatic<JOptionPane> dialogs = inTheWindow(() -> {
                Parts.button(dialog, "Ignore").doClick();
                return mockStatic(JOptionPane.class, call -> told.add(call.getArgument(1)));
            });
            assertEquals(1, table(dialog).getRowCount());
            assertEquals(0, changes.get(), "it isn't saved yet");
            payments = List.of(payment(2));
            answered.countDown();
            inTheWindow(() -> {
                Parts.button(dialog, "Ignore").doClick();
                return null;
            });

            Parts.until(() -> !told.isEmpty() && table(dialog).getRowCount() == 1, () -> Parts.texts(dialog));
            inTheWindow(() -> {
                dialogs.close();
                dialog.dispose();
                return null;
            });
            assertEquals(List.of("Couldn't ignore the payment: the disk is full"), told);
            assertEquals(List.of("WARNING: Couldn't ignore the payment"), log.all());
            assertEquals(1, changes.get());
        }
    }

    @Test
    void nothingOpensForAPaymentWhoseWindowWasClosed() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        LpPaymentsDialog dialog = payments(new AtomicInteger());
        MockedConstruction<LpPurchaseDialog> windows = inTheWindow(() -> {
            MockedConstruction<LpPurchaseDialog> made = windows();
            Parts.button(dialog, "Record...").doClick();
            return made;
        });
        verify(purchases, timeout(5_000)).purchaseFrom(any(), anyInt(), anyLong(), anyLong(), any(), any(), any());

        inTheWindow(() -> {
            dialog.dispose();
            return null;
        });
        answered.countDown();
        Thread.sleep(200);
        afterEverythingBefore(windows::close);

        assertEquals(List.of(), opened);
    }
}
