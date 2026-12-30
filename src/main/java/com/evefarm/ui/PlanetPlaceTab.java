package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetSystem;
import com.evefarm.service.PlanetPlanService.Candidate;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.PlanetsThere;
import com.evefarm.service.TableServices;
import com.evefarm.ui.PlanetSystemsTableModel.Row;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.util.List;
import java.util.stream.Collectors;

final class PlanetPlaceTab extends JPanel {

    private static final int SYSTEMS_HEIGHT = 270;

    private final PlanetSystemsTableModel systemsModel;
    private final PlanetResourcesTableModel resourcesModel = new PlanetResourcesTableModel();
    private final JTable systemsTable = new WideTable();
    private final JTable resourcesTable = new WideTable();
    private final JLabel systemsNote = UiColors.mutedLabel(" ");
    private final JLabel resourcesNote = UiColors.mutedLabel(" ");
    private final transient EmptyHint hint;

    PlanetPlaceTab(TableServices tableServices, SettingsDao settingsDao, Planning planning) {
        super(new BorderLayout());
        systemsModel = new PlanetSystemsTableModel((systemId, use) ->
                planning.change(setup -> setup.leavingOut(systemId, !use)));
        SortableTables.withColumnChooser(systemsTable, systemsModel, "planetSystems",
                tableServices.columns());
        SortableTables.withColumnChooser(resourcesTable, resourcesModel, "planetResources",
                tableServices.columns());
        RefiningParts.finish(tableServices.icons(), systemsTable, systemsModel);
        RefiningParts.finish(tableServices.icons(), resourcesTable, resourcesModel);
        hint = EmptyHint.in(systemsTable);
        JPanel systems = RefiningParts.titled("Systems", systemsTable, systemsNote);
        JPanel resources = RefiningParts.titled("Raw resources", resourcesTable, resourcesNote);
        systems.setBorder(Borders.empty(6, 8, 0, 8));
        resources.setBorder(Borders.empty(0, 8, 8, 8));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, systems, resources);
        split.setBorder(BorderFactory.createEmptyBorder());
        DividerMemory.install(split, settingsDao, SettingsDao.PLANET_PLACE_DIVIDER, SYSTEMS_HEIGHT);
        add(split, BorderLayout.CENTER);
    }

    void say(String text) {
        systemsModel.setRows(List.of());
        resourcesModel.setRows(List.of());
        systemsNote.setText(" ");
        resourcesNote.setText(" ");
        hint.say(text);
    }

    void show(List<PlanetSystem> systems, Situation situation, PlanetPlanSetup setup) {
        List<Row> rows = systems.stream().map(system -> new Row(system,
                !system.closed() && !setup.leftOutSystems().contains(system.id()), colonies(system, situation)))
                .toList();
        List<PlanetSystem> used = rows.stream().filter(Row::used).map(Row::system).toList();
        List<PlanetResourcesTableModel.Row> resources = PlanetResourcesTableModel.rows(PlanetsThere.in(used),
                situation.chains());
        systemsModel.setRows(rows);
        resourcesModel.setRows(resources);
        TableStyler.packColumns(systemsTable);
        TableStyler.packColumns(resourcesTable);
        systemsNote.setText(PlanetText.counted(used.stream().mapToLong(system -> system.planets().size()).sum(),
                "planet", "planets") + " in " + PlanetText.counted(used.size(), "system", "systems"));
        long here = resources.stream().filter(resource -> resource.planets() > 0).count();
        resourcesNote.setText(here == resources.size() ? "All of them are here"
                : here + " of " + resources.size() + " are here");
    }

    static String colonies(PlanetSystem system, Situation situation) {
        return situation.candidates().stream().flatMap(candidate -> candidate.planets().stream()
                        .filter(planet -> planet.systemId() == system.id()).map(planet -> colony(system, planet, candidate)))
                .collect(Collectors.joining(", "));
    }

    private static String colony(PlanetSystem system, Planet planet, Candidate candidate) {
        return system.nameOf(planet) + " (" + candidate.name() + ")";
    }
}
