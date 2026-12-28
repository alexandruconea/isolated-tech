package com.evefarm.service;

import com.evefarm.db.dao.PlanetCatalogDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.StaticData;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetSchematic;
import com.evefarm.util.CsvTable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

public final class PlanetCatalogService {

    private static final Logger LOG = Logger.getLogger(PlanetCatalogService.class.getName());
    static final String SCHEMATICS = "planetSchematics.csv";
    static final String SCHEMATIC_TYPES = "planetSchematicsTypeMap.csv";
    private static final Set<Integer> RAW_RESOURCE_GROUPS = Set.of(1032, 1033, 1035);
    private static final Set<Integer> PIN_GROUPS = Set.of(PlanetItem.COMMAND_CENTER_GROUP, PlanetItem.FACTORY_GROUP,
            PlanetItem.STORAGE_GROUP, PlanetItem.LAUNCHPAD_GROUP, PlanetItem.EXTRACTOR_CONTROL_GROUP);

    private final StaticData staticData;
    private final PlanetCatalogDao catalogDao;
    private final CatalogRefresh refresh;
    private volatile PlanetCatalog cached;

    public PlanetCatalogService(StaticData staticData, PlanetCatalogDao catalogDao, SettingsDao settingsDao) {
        this.staticData = staticData;
        this.catalogDao = catalogDao;
        this.refresh = new CatalogRefresh(settingsDao, SettingsDao.PLANETARY_CATALOG_IMPORTED_AT,
                "the planetary data");
    }

    public PlanetCatalog catalog() {
        PlanetCatalog catalog = cached;
        if (catalog == null) {
            catalog = catalogDao.loadAll();
            cached = catalog;
        }
        return catalog;
    }

    public void refreshIfStale() {
        refresh.ifDue(() -> !catalog().isEmpty(), this::download);
    }

    private void download() {
        PlanetCatalog catalog;
        try {
            Map<String, String> files = staticData.files(SCHEMATICS, SCHEMATIC_TYPES, StaticData.TYPES);
            catalog = parse(files.get(SCHEMATICS), files.get(SCHEMATIC_TYPES), files.get(StaticData.TYPES));
        } catch (RuntimeException e) {
            throw new IllegalStateException("Couldn't download EVE's planetary data from Fuzzwork", e);
        }
        if (catalog.isEmpty()) {
            throw new IllegalStateException("No planetary data found in the SDE export - has its format changed?");
        }
        catalogDao.replaceAll(catalog);
        cached = null;
        LOG.info("Imported " + catalog.schematics().size() + " planetary schematics");
    }

    static PlanetCatalog parse(String schematicsCsv, String typeMapCsv, String typesCsv) {
        CsvTable typeMap = CsvTable.parse(typeMapCsv);
        Map<Integer, Map<Integer, Integer>> inputs = new HashMap<>();
        Map<Integer, int[]> outputs = new HashMap<>();
        Set<Integer> commodities = new HashSet<>();
        for (List<String> row : typeMap.rows()) {
            Integer schematicId = typeMap.integer(row, "schematicID");
            Integer typeId = typeMap.integer(row, "typeID");
            Integer quantity = typeMap.integer(row, "quantity");
            Integer isInput = typeMap.integer(row, "isInput");
            if (schematicId == null || typeId == null || quantity == null || quantity <= 0 || isInput == null) {
                continue;
            }
            commodities.add(typeId);
            if (isInput == 1) {
                inputs.computeIfAbsent(schematicId, ignored -> new LinkedHashMap<>()).put(typeId, quantity);
            } else {
                outputs.put(schematicId, new int[]{typeId, quantity});
            }
        }

        CsvTable schematicTable = CsvTable.parse(schematicsCsv);
        Map<Integer, PlanetSchematic> schematics = new LinkedHashMap<>();
        for (List<String> row : schematicTable.rows()) {
            Integer id = schematicTable.integer(row, "schematicID");
            String name = schematicTable.text(row, "schematicName");
            Integer cycle = schematicTable.integer(row, "cycleTime");
            if (id == null || name == null || cycle == null || cycle <= 0 || !outputs.containsKey(id)
                    || !inputs.containsKey(id)) {
                continue;
            }
            int[] output = outputs.get(id);
            schematics.put(id, new PlanetSchematic(id, name, cycle, output[0], output[1],
                    Map.copyOf(inputs.get(id))));
        }

        CsvTable types = CsvTable.parse(typesCsv);
        Map<Integer, PlanetItem> items = new LinkedHashMap<>();
        for (List<String> row : types.rows()) {
            Integer typeId = types.integer(row, "typeID");
            Integer groupId = types.integer(row, "groupID");
            String name = types.text(row, "typeName");
            Integer published = types.integer(row, "published");
            if (typeId == null || groupId == null || name == null || published == null || published != 1
                    || !(commodities.contains(typeId) || RAW_RESOURCE_GROUPS.contains(groupId)
                    || PIN_GROUPS.contains(groupId))) {
                continue;
            }
            Double volume = types.decimal(row, "volume");
            Double capacity = types.decimal(row, "capacity");
            items.put(typeId, new PlanetItem(typeId, name, groupId, volume == null ? 0 : volume,
                    capacity == null ? 0 : capacity));
        }
        return new PlanetCatalog(schematics, items);
    }
}
