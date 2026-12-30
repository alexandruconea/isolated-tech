package com.evefarm.ui;

import com.evefarm.service.LpPurchaseService;
import com.evefarm.service.LpPurchaseService.Candidate;
import com.evefarm.service.LpPurchaseService.PendingPayment;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.ComboSizing;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.InlineCompletion;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.ColumnWidthMemory;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Scale;
import com.evefarm.util.Completions;
import com.evefarm.util.Text;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class LpPaymentsDialog extends JDialog {

    private final TableServices tableServices;
    private final LpPurchaseService lpPurchaseService;
    private final Runnable onChanged;
    private final LpPaymentsTableModel model = new LpPaymentsTableModel();
    private final JTable table = new JTable(model);
    private final DefaultComboBoxModel<Candidate> offerModel = new DefaultComboBoxModel<>();
    private final JComboBox<Candidate> offerCombo = new JComboBox<>(offerModel);
    private final JTextField findField = new JTextField(16);
    private final JButton recordButton = new JButton("Record...", Icons.ADD);
    private final JButton ignoreButton = new JButton("Ignore", Icons.CANCEL);
    private final JLabel statusLabel = UiColors.mutedLabel("Looking up the offers of each store...");
    private List<PendingPayment> payments = new ArrayList<>();

    LpPaymentsDialog(Window owner, TableServices tableServices, LpPurchaseService lpPurchaseService,
                     Runnable onChanged) {
        super(owner, "LP Store Payments", ModalityType.APPLICATION_MODAL);
        this.tableServices = tableServices;
        this.lpPurchaseService = lpPurchaseService;
        this.onChanged = onChanged;
        buildUi();
        load();
        setSize(Scale.size(960, 480));
        setLocationRelativeTo(owner);
    }

    private void buildUi() {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showCandidates();
            }
        });
        TableStyler.style(table);
        EveEntityCells.install(table, tableServices.icons());
        ColumnWidthMemory.install(table, "lpPayments", tableServices.columns());
        ComboSizing.fix(offerCombo, 300);
        offerCombo.setToolTipText("The offer you bought with this payment, and how many times. Listed and sold "
                + "count the units of the item put up for sale and sold in the 30 days after the payment, in assets "
                + "what you have now. The offers that fit them best come first");
        Inputs.search(findField, "Find an offer");
        ComboSizing.input(findField);
        findField.setToolTipText("Show only the offers whose name has this text");
        findField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                showCandidates();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                showCandidates();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                showCandidates();
            }
        });
        InlineCompletion.install(findField, InlineCompletion.Use.SEARCH,
                typed -> Completions.ofSearch(typed, offeredItems()));
        recordButton.setToolTipText("Record the purchase with the chosen offer");
        recordButton.addActionListener(e -> record());
        ignoreButton.setToolTipText("This payment needs no record. It won't be shown again");
        ignoreButton.addActionListener(e -> ignore());
        statusLabel.setToolTipText("Payments to LP stores from your wallet journal that are not recorded yet. "
                + "Run Update > Journal to see the newest ones");

        JPanel choose = new JPanel(Layouts.gridBag());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(0, 0, 3, 8);
        c.anchor = GridBagConstraints.WEST;
        choose.add(new JLabel("Offer:"), c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        choose.add(offerCombo, c);
        c.gridx = 0;
        c.gridy = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        choose.add(new JLabel("Find:"), c);
        c.gridx = 1;
        c.insets = new Insets(3, 0, 0, 0);
        choose.add(findField, c);

        JPanel content = new JPanel(Layouts.border(0, 8));
        content.add(statusLabel, BorderLayout.NORTH);
        content.add(new JScrollPane(table), BorderLayout.CENTER);
        content.add(choose, BorderLayout.SOUTH);
        Dialogs.fill(this, content, Dialogs.confirming(this, recordButton, ignoreButton, Dialogs.close(this)));
        showCandidates();
    }

    private void load() {
        BackgroundLoader.load(lpPurchaseService::pendingPayments, loaded -> {
            payments = new ArrayList<>(loaded);
            showPayments();
        }, "the LP Store payments", failure -> statusLabel.setText("Couldn't look up the payments: "
                + failure.getMessage()));
    }

    private void showPayments() {
        model.setRows(List.copyOf(payments));
        TableStyler.packColumns(table);
        statusLabel.setText(payments.isEmpty() ? "Every LP Store payment is recorded."
                : Text.count(payments.size(), "payment")
                        + " not recorded yet. Pick one, check the offer and click Record.");
        if (!payments.isEmpty()) {
            table.setRowSelectionInterval(0, 0);
        }
        showCandidates();
    }

    private PendingPayment selected() {
        return model.shownAt(table, table.getSelectedRow());
    }

    private List<String> offeredItems() {
        PendingPayment payment = selected();
        return payment == null ? List.of()
                : payment.candidates().stream().map(candidate -> candidate.offer().itemName()).toList();
    }

    private void showCandidates() {
        PendingPayment payment = selected();
        String find = findField.getText().strip().toLowerCase(Locale.ROOT);
        offerModel.removeAllElements();
        if (payment != null) {
            payment.candidates().stream()
                    .filter(candidate -> candidate.label().toLowerCase(Locale.ROOT).contains(find))
                    .forEach(offerModel::addElement);
        }
        offerCombo.setEnabled(offerModel.getSize() > 0);
        recordButton.setEnabled(payment != null && offerModel.getSize() > 0);
        ignoreButton.setEnabled(payment != null);
    }

    private void record() {
        PendingPayment payment = selected();
        Candidate candidate = (Candidate) offerCombo.getSelectedItem();
        if (payment == null || candidate == null) {
            return;
        }
        LpPurchaseDialog.record(this, () -> lpPurchaseService.purchaseFrom(candidate.offer(),
                        candidate.times(), payment.payment().characterId(), payment.payment().corporationId(),
                        payment.corporationName(), payment.payment().date(), payment.payment().entryId()),
                purchase -> save(payment, "record the purchase",
                        () -> lpPurchaseService.record(purchase)));
    }

    private void ignore() {
        PendingPayment payment = selected();
        if (payment != null) {
            save(payment, "ignore the payment",
                    () -> lpPurchaseService.ignorePayment(payment.payment().entryId()));
        }
    }

    private void save(PendingPayment payment, String what, Runnable work) {
        payments.remove(payment);
        showPayments();
        BackgroundSaver.save(this, getTitle(), what, work, onChanged, this::load);
    }
}
