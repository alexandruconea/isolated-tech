package com.evefarm.service;

import com.evefarm.db.dao.MarketTreeDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.StaticData;
import com.evefarm.model.MarketTree;
import com.evefarm.util.CsvTable;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

public final class MarketTreeService {

    private static final Logger LOG = Logger.getLogger(MarketTreeService.class.getName());
    private static final String GROUPS = "invMarketGroups.csv";

    private final StaticData staticData;
    private final MarketTreeDao marketTreeDao;
    private final CatalogRefresh refresh;
    private MarketTree tree;

    public MarketTreeService(StaticData staticData, MarketTreeDao marketTreeDao, SettingsDao settingsDao) {
        this(staticData, marketTreeDao, settingsDao, Clock.systemUTC());
    }

    MarketTreeService(StaticData staticData, MarketTreeDao marketTreeDao, SettingsDao settingsDao, Clock clock) {
        this.staticData = staticData;
        this.marketTreeDao = marketTreeDao;
        this.refresh = new CatalogRefresh(settingsDao, SettingsDao.MARKET_GROUPS_IMPORTED_AT,
                "the groups of the market", clock);
    }

    public synchronized MarketTree saved() {
        if (tree == null) {
            tree = marketTreeDao.load();
        }
        return tree;
    }

    private synchronized void use(MarketTree downloaded) {
        tree = downloaded;
    }

    public Optional<MarketTree> refreshIfStale() {
        return refresh.ifDue(() -> !saved().isEmpty(), this::download) ? Optional.of(saved()) : Optional.empty();
    }

    private void download() {
        Map<String, String> files = staticData.files(GROUPS, StaticData.TYPES);
        MarketTree downloaded = parse(files.get(GROUPS), files.get(StaticData.TYPES));
        if (downloaded.isEmpty()) {
            throw new IllegalStateException("Nothing sold on the market was found in the static data - has its format "
                    + "changed?");
        }
        marketTreeDao.replaceAll(downloaded);
        use(downloaded);
        LOG.info("Imported " + downloaded.items().size() + " items sold on the market");
    }

    static MarketTree parse(String groupsCsv, String typesCsv) {
        CsvTable groupTable = CsvTable.parse(groupsCsv);
        List<MarketTree.Group> groups = new ArrayList<>();
        for (List<String> row : groupTable.rows()) {
            Integer id = groupTable.integer(row, "marketGroupID");
            String name = groupTable.text(row, "marketGroupName");
            if (id != null && name != null) {
                groups.add(new MarketTree.Group(id, groupTable.integer(row, "parentGroupID"), name));
            }
        }
        CsvTable typeTable = CsvTable.parse(typesCsv);
        List<MarketTree.Item> items = new ArrayList<>();
        for (List<String> row : typeTable.rows()) {
            Integer typeId = typeTable.integer(row, "typeID");
            Integer groupId = typeTable.integer(row, "marketGroupID");
            String name = typeTable.text(row, "typeName");
            if (typeId != null && groupId != null && name != null && "1".equals(typeTable.text(row, "published"))) {
                items.add(new MarketTree.Item(typeId, groupId, name, volume(typeTable, row)));
            }
        }
        return new MarketTree(groups, items);
    }

    private static double volume(CsvTable types, List<String> row) {
        Double packaged = types.decimal(row, "packagedVolume");
        Double volume = packaged == null || packaged <= 0 ? types.decimal(row, "volume") : packaged;
        return volume == null ? 0 : volume;
    }
}
