package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.AgentRow;
import com.evefarm.service.AgentImportService;
import com.evefarm.service.AgentService;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.FontAwesome;
import com.evefarm.ui.base.UiColors;
import com.evefarm.util.DateUtil;
import com.evefarm.util.Text;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class AgentsPanel extends TabPanel {

    private static final Logger LOG = Logger.getLogger(AgentsPanel.class.getName());
    private static final String PANEL_KEY = "agents";

    private final TableServices tableServices;
    private final AgentService agentService;
    private final AgentImportService agentImportService;
    private final SettingsDao settingsDao;
    private final AgentsTableModel tableModel = new AgentsTableModel();
    private final JButton refreshButton = new JButton("Refresh Agent Data...");
    private final JButton mapButton = new JButton("Show on Map", FontAwesome.menu("map"));
    private final JLabel statusLabel = UiColors.mutedLabel(" ");
    private final AtomicInteger statusGeneration = new AtomicInteger();
    private final JPanel filterBarContainer = new JPanel();
    private final JTable table = new JTable();
    private final JLabel countLabel = new JLabel("0 agents");
    private DataTablePanelSupport<AgentRow> support;
    private Long wanted;

    public AgentsPanel(TableServices tableServices, AgentService agentService, AgentImportService agentImportService,
                       SettingsDao settingsDao, LongConsumer showOnMap) {
        this.tableServices = tableServices;
        this.agentService = agentService;
        this.agentImportService = agentImportService;
        this.settingsDao = settingsDao;
        initComponents();
        postInit(showOnMap);
    }

    private void postInit(LongConsumer showOnMap) {
        refreshButton.addActionListener(e -> refreshAgentData());
        updateStatusLabel();

        support = new DataTablePanelSupport<>(tableServices, PANEL_KEY, tableModel, table, filterBarContainer,
                countLabel, "agents", agentService::all);
        support.setOnRowsShown(this::revealWanted);
        support.setEmptyText("No agents yet.\nClick Refresh Agent Data... to download the agents of EVE.");
        support.init();
        ZkillboardLinks.install(table);
        MapLink.install(table, showOnMap);
        mapButton.setToolTipText("Show the selected agent on the map. A double-click on an agent does the same");
        mapButton.setEnabled(false);
        mapButton.addActionListener(e -> MapLink.ofRow(table, table.getSelectedRow())
                .ifPresent(link -> showOnMap.accept(link.agentId())));
        table.getSelectionModel().addListSelectionListener(e ->
                mapButton.setEnabled(MapLink.ofRow(table, table.getSelectedRow()).isPresent()));
        agentImportService.addImportListener(() -> SwingUtilities.invokeLater(() -> {
            updateStatusLabel();
            support.reload();
        }));
    }

    @Override
    public void onShown() {
        support.reload();
    }

    @Override
    void onDataUpdated(boolean selected) {
    }

    void reveal(long agentId) {
        wanted = agentId;
    }

    private void revealWanted() {
        if (wanted == null) {
            return;
        }
        long agentId = wanted;
        wanted = null;
        if (support.reveal(agent -> agent.agentId() == agentId)) {
            table.requestFocusInWindow();
        }
    }

    private void refreshAgentData() {
        refreshButton.setEnabled(false);
        refreshButton.setText("Importing...");
        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() {
                return agentImportService.importAgents();
            }

            @Override
            protected void done() {
                refreshButton.setEnabled(true);
                refreshButton.setText("Refresh Agent Data...");
                try {
                    int count = get();
                    updateStatusLabel();
                    support.reload();
                    JOptionPane.showMessageDialog(AgentsPanel.this,
                            "Imported " + Text.count(count) + " agents.",
                            "Refresh Agent Data", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception e) {
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    LOG.log(Level.WARNING, "Failed to import agent data", cause);
                    JOptionPane.showMessageDialog(AgentsPanel.this,
                            "Failed to import agent data: " + cause.getMessage(),
                            "Refresh Agent Data", JOptionPane.ERROR_MESSAGE);
                }
            }
        }.execute();
    }

    private void updateStatusLabel() {
        String lastImported = settingsDao.get(SettingsDao.AGENTS_LAST_IMPORTED_AT).orElse(null);
        String status = lastImported == null ? "Never imported yet"
                : "Last imported: " + DateUtil.formatIsoInstant(lastImported);
        statusLabel.setText(status);
        if (lastImported != null) {
            BackgroundLoader.load(statusGeneration, agentService::hasAgentsWithoutLocationIds, without -> {
                if (without) {
                    statusLabel.setText(status + " - click Refresh Agent Data once to add the zKillboard links.");
                }
            }, "the agent catalog");
        }
    }

    private void initComponents() {
        setLayout(new BorderLayout());

        JPanel toolbar = new JPanel(new BorderLayout(8, 0));
        toolbar.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        toolbar.add(refreshButton, BorderLayout.WEST);
        toolbar.add(statusLabel, BorderLayout.CENTER);
        toolbar.add(mapButton, BorderLayout.EAST);
        add(toolbar, BorderLayout.NORTH);

        JPanel centerPanel = new JPanel(new BorderLayout(0, 6));
        centerPanel.setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
        centerPanel.add(filterBarContainer, BorderLayout.NORTH);
        centerPanel.add(new JScrollPane(table), BorderLayout.CENTER);
        centerPanel.add(countLabel, BorderLayout.SOUTH);
        add(centerPanel, BorderLayout.CENTER);
    }
}
