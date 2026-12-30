package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.model.AbyssalRun;
import com.evefarm.service.AbyssRunService.Details;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.ButtonSizing;
import com.evefarm.ui.base.Clicks;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Gaps;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.util.DateUtil;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.function.BiConsumer;

public final class AbyssPanel extends TabPanel {

    private static final String PANEL_KEY = "abyss";
    private static final Color SURVIVED_ON_DARK = new Color(193, 212, 169);
    private static final Color SURVIVED_ON_LIGHT = new Color(0x3d, 0x7a, 0x2a);

    private final AppContext appContext;
    private final AbyssTracking tracking;
    private final AbyssStatsPane stats;
    private final JButton addButton = new JButton("Add Run...", Icons.ADD);
    private final JButton editButton = new JButton("Edit...", Icons.EDIT);
    private final JButton deleteButton = new JButton("Delete", Icons.REMOVE);
    private final JButton ignoredButton = new JButton("Ignored Items...", Icons.EYE);
    private final AbyssRunsTableModel tableModel = new AbyssRunsTableModel();
    private final TableCellRenderer resultRenderer = new ResultRenderer();
    private final JTable table = new JTable() {
        @Override
        public TableCellRenderer getCellRenderer(int row, int column) {
            String key = tableModel.columns().get(convertColumnIndexToModel(column)).key();
            return AbyssRunsTableModel.RESULT_COLUMN.equals(key) ? resultRenderer : super.getCellRenderer(row, column);
        }
    };
    private final JPanel filterBarContainer = new JPanel();
    private final JLabel countLabel = new JLabel("0 runs");
    private final DataTablePanelSupport<AbyssalRun> support;

    public AbyssPanel(AppContext appContext, BiConsumer<String, String> notifier) {
        this.appContext = appContext;
        support = new DataTablePanelSupport<>(appContext.tableServices, PANEL_KEY, tableModel, table,
                filterBarContainer, countLabel, "run", appContext.abyssRunService::runs);
        tracking = new AbyssTracking(appContext, notifier, this, support::reload);
        stats = new AbyssStatsPane(appContext.tableColumnStateDao);
        initComponents();
        postInit();
    }

    private void postInit() {
        addButton.addActionListener(e -> openRun(null));
        editButton.addActionListener(e -> editSelected());
        deleteButton.addActionListener(e -> deleteSelected());
        ignoredButton.setToolTipText("Items that are never counted as loot, such as your own ammo");
        ignoredButton.addActionListener(e -> AbyssIgnoredItemsDialog.open(SwingUtilities.getWindowAncestor(this),
                appContext.abyssRunService, appContext.itemIconService, () -> {
                }));

        support.setOnRowsShown(() -> stats.show(support.visibleRows()));
        support.setEmptyText("No runs yet.\nClick Start Tracking before you take a filament in EVE, or Add Run... to "
                + "write one down.");
        support.init();
        table.getSelectionModel().addListSelectionListener(e -> updateRunButtons());
        updateRunButtons();
        Clicks.twice(table, point -> tableModel.shownAt(table, table.rowAtPoint(point)), this::openRun);
    }

    @Override
    public void onShown() {
        tracking.reloadVoice();
        support.reload();
    }

    @Override
    void onDataUpdated(boolean selected) {
    }

    @Override
    public void refreshCharacterFilter() {
        tracking.reloadCharacters();
        support.reload();
    }

    private AbyssalRun selectedRun() {
        return tableModel.shownAt(table, table.getSelectedRow());
    }

    private void openRun(AbyssalRun run) {
        Window owner = SwingUtilities.getWindowAncestor(this);
        if (run == null) {
            new AbyssRunDialog(owner, appContext, null, Details.OF_A_NEW_RUN, support::reload).setVisible(true);
            return;
        }
        BackgroundLoader.loadToOpen(this, "Abyss Run", () -> appContext.abyssRunService.details(run),
                details -> new AbyssRunDialog(owner, appContext, run, details, support::reload).setVisible(true),
                "the run");
    }

    private void updateRunButtons() {
        boolean selected = selectedRun() != null;
        editButton.setEnabled(selected);
        deleteButton.setEnabled(selected);
    }

    private void editSelected() {
        AbyssalRun run = selectedRun();
        if (run != null) {
            openRun(run);
        }
    }

    private void deleteSelected() {
        AbyssalRun run = selectedRun();
        if (run == null) {
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Delete the " + AbyssRunsTableModel.formatDuration(run.durationSeconds()) + " run of "
                        + run.characterName() + " from " + DateUtil.format(run.startedAt()) + "?",
                "Delete Run", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }
        BackgroundSaver.save(this, "Delete Run", "delete the run", () -> appContext.abyssRunService.delete(run.id()),
                support::reload);
    }

    private void initComponents() {
        setLayout(new BorderLayout());

        add(tracking.pane(), BorderLayout.NORTH);

        JPanel runButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        runButtons.add(ButtonSizing.row(6, addButton, editButton, deleteButton));
        runButtons.add(Gaps.across(6));
        runButtons.add(ignoredButton);
        JPanel runsTop = new JPanel(Layouts.border(0, 6));
        runsTop.add(runButtons, BorderLayout.NORTH);
        runsTop.add(filterBarContainer, BorderLayout.CENTER);
        JPanel runsPanel = new JPanel(Layouts.border(0, 6));
        runsPanel.setBorder(Borders.empty(8, 8, 4, 8));
        runsPanel.add(runsTop, BorderLayout.NORTH);
        runsPanel.add(new JScrollPane(table), BorderLayout.CENTER);
        runsPanel.add(countLabel, BorderLayout.SOUTH);

        add(stats.below(runsPanel), BorderLayout.CENTER);
    }

    private static final class ResultRenderer extends DefaultTableCellRenderer {

        ResultRenderer() {
            putClientProperty("html.disable", Boolean.TRUE);
        }

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean isSelected, boolean hasFocus,
                                                       int row, int column) {
            super.getTableCellRendererComponent(t, value, isSelected, hasFocus, row, column);
            if (!isSelected) {
                setBackground(TableStyler.rowBackground(t, row));
                setForeground(resultColor(t, value));
            }
            return this;
        }
    }

    static Color resultColor(JTable table, Object value) {
        if (AbyssRunsTableModel.SURVIVED.equals(value)) {
            return FlatLaf.isLafDark() ? SURVIVED_ON_DARK : SURVIVED_ON_LIGHT;
        }
        if (value != null && !String.valueOf(value).isBlank()) {
            return UiColors.danger();
        }
        return table.getForeground();
    }
}
