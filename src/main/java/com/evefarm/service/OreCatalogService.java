package com.evefarm.service;

import com.evefarm.db.dao.OreDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.StaticData;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreMaterial;
import com.evefarm.util.CsvTable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class OreCatalogService {

    private static final Logger LOG = Logger.getLogger(OreCatalogService.class.getName());
    private static final String MATERIALS = "invTypeMaterials.csv";
    private static final int ASTEROID_CATEGORY_ID = 25;
    private static final Set<Integer> OTHER_GROUP_IDS = Set.of(711, 4168, 4915);
    private static final String COMPRESSED_PREFIX = "Compressed ";
    private static final String BATCH_COMPRESSED_PREFIX = "Batch Compressed ";

    private final StaticData staticData;
    private final OreDao oreDao;
    private final CatalogRefresh refresh;
    private volatile OreCatalog cached;

    private record Type(int typeId, int groupId, String name, double volume, int portionSize, boolean onMarket) {
    }

    public OreCatalogService(StaticData staticData, OreDao oreDao, SettingsDao settingsDao) {
        this.staticData = staticData;
        this.oreDao = oreDao;
        this.refresh = new CatalogRefresh(settingsDao, SettingsDao.ORE_CATALOG_IMPORTED_AT, "the ore catalog");
    }

    public OreCatalog catalog() {
        OreCatalog catalog = cached;
        if (catalog == null) {
            catalog = oreDao.load();
            cached = catalog;
        }
        return catalog;
    }

    public Map<Integer, Ore> ores() {
        return catalog().ores();
    }

    public void refreshIfStale() {
        try {
            refresh.ifDue(() -> oreDao.countNamed() > 0, this::download);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Failed to import the ore catalog - compressed and refined values need it", e);
        }
    }

    private void download() {
        Map<String, String> files = staticData.files(StaticData.GROUPS, StaticData.TYPES, MATERIALS);
        OreCatalog catalog = parse(files.get(StaticData.GROUPS), files.get(StaticData.TYPES), files.get(MATERIALS));
        if (catalog.ores().isEmpty()) {
            throw new IllegalStateException("No ores found in the SDE export - has its format changed?");
        }
        oreDao.replaceAll(catalog);
        cached = null;
        LOG.info("Imported " + catalog.ores().size() + " ore types");
    }

    static OreCatalog parse(String groupsCsv, String typesCsv, String materialsCsv) {
        CsvTable groups = CsvTable.parse(groupsCsv);
        Map<Integer, String> oreGroups = new HashMap<>();
        for (List<String> row : groups.rows()) {
            Integer groupId = groups.integer(row, "groupID");
            Integer categoryId = groups.integer(row, "categoryID");
            if (groupId != null && (OTHER_GROUP_IDS.contains(groupId)
                    || categoryId != null && categoryId == ASTEROID_CATEGORY_ID)) {
                oreGroups.put(groupId, groups.text(row, "groupName"));
            }
        }

        CsvTable types = CsvTable.parse(typesCsv);
        Map<String, Type> oreTypes = new LinkedHashMap<>();
        Set<Integer> oreTypeIds = new HashSet<>();
        for (List<String> row : types.rows()) {
            Integer typeId = types.integer(row, "typeID");
            Integer groupId = types.integer(row, "groupID");
            String name = types.text(row, "typeName");
            Integer published = types.integer(row, "published");
            if (typeId == null || groupId == null || name == null || !oreGroups.containsKey(groupId)
                    || published == null || published != 1) {
                continue;
            }
            Integer portion = types.integer(row, "portionSize");
            Double volume = types.decimal(row, "volume");
            oreTypes.put(name, new Type(typeId, groupId, name, volume == null ? 0 : volume,
                    portion == null || portion < 1 ? 1 : portion, types.integer(row, "marketGroupID") != null));
            oreTypeIds.add(typeId);
        }

        CsvTable materialTable = CsvTable.parse(materialsCsv);
        Map<Integer, Map<Integer, Long>> materials = new HashMap<>();
        for (List<String> row : materialTable.rows()) {
            Integer typeId = materialTable.integer(row, "typeID");
            Integer materialId = materialTable.integer(row, "materialTypeID");
            Long quantity = materialTable.number(row, "quantity");
            if (typeId != null && materialId != null && quantity != null && quantity > 0
                    && oreTypeIds.contains(typeId)) {
                materials.computeIfAbsent(typeId, ignored -> new LinkedHashMap<>()).put(materialId, quantity);
            }
        }

        Map<Integer, Ore> ores = new LinkedHashMap<>();
        Set<Integer> materialIds = new HashSet<>();
        for (Type type : oreTypes.values()) {
            if (type.name().startsWith(COMPRESSED_PREFIX) || type.name().startsWith(BATCH_COMPRESSED_PREFIX)) {
                continue;
            }
            Type compressed = oreTypes.get(COMPRESSED_PREFIX + type.name());
            Type batch = oreTypes.get(BATCH_COMPRESSED_PREFIX + type.name());
            Map<Integer, Long> contents = materials.getOrDefault(type.typeId(),
                    OreFacts.averageMaterials(type.typeId()));
            materialIds.addAll(contents.keySet());
            ores.put(type.typeId(), new Ore(type.typeId(), type.name(), type.groupId(),
                    oreGroups.get(type.groupId()), type.volume(), type.portionSize(),
                    type.onMarket() && !OreFacts.isLeftOut(type.typeId()),
                    compressed == null ? null : compressed.typeId(), compressed == null ? 0 : compressed.volume(),
                    batch == null ? null : batch.typeId(), batch == null ? 0 : batch.volume(), contents));
        }
        return new OreCatalog(ores, materials(types, materialIds));
    }

    private static Map<Integer, OreMaterial> materials(CsvTable types, Set<Integer> materialIds) {
        Map<Integer, OreMaterial> materials = new LinkedHashMap<>();
        for (List<String> row : types.rows()) {
            Integer typeId = types.integer(row, "typeID");
            Integer groupId = types.integer(row, "groupID");
            String name = types.text(row, "typeName");
            Double volume = types.decimal(row, "volume");
            if (typeId != null && groupId != null && name != null && materialIds.contains(typeId)) {
                materials.put(typeId, new OreMaterial(typeId, name, volume == null ? 0 : volume, groupId));
            }
        }
        return materials;
    }
}
