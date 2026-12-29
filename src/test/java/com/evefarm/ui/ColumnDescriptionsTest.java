package com.evefarm.ui;

import com.evefarm.model.OreKind;
import com.evefarm.service.MarketPlaces;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColumnDescriptionsTest {

    @Test
    void everyColumnSaysWhatItShowsInPlainText() {
        List<ColumnTableModel<?>> models = List.of(new AbyssRunsTableModel(), new AgentsTableModel(),
                new AssetsTableModel(), new BuildOrBuyTableModel((typeId, build) -> {
                }), new ChainTableModel(), new ComparisonTableModel(MarketPlaces.hubs(), 0),
                new ConstellationsTableModel(null), new ConstellationsTableModel("Robotics"),
                new ContractsTableModel(), new DecryptorOptionsTableModel(), new DropsTableModel(),
                new GasReactionsTableModel(), new IndustryJobsTableModel(), new IndustryMaterialsTableModel(),
                new JournalTableModel(), new KillsTableModel(), new LpGainsTableModel(), new LpHoldingsTableModel(),
                new LpLotsTableModel(), new LpPaymentsTableModel(), new LpStoreTableModel(),
                new MarketOrdersTableModel(), new MiningTableModel(), new OfficersTableModel(),
                new OreNeedsTableModel(), new OrePurchasesTableModel(), new OreValuesTableModel(OreKind.ORE),
                new OreValuesTableModel(OreKind.ICE), new OreValuesTableModel(OreKind.MOON),
                new OreValuesTableModel(OreKind.GAS), new PlanTableModel(),
                new PlanetCharactersTableModel(List.of(), Set.of()), new PlanetNeedsTableModel((typeId, buy) -> {
                }), new PlanetProductsTableModel(), new PlanetResourcesTableModel(),
                new PlanetSystemsTableModel((systemId, use) -> {
                }), new PlanetTemplateSpotsTableModel(), new PlanetTemplatesTableModel(), new PriceDaysTableModel(),
                new PriceListTableModel(), new RefinedMaterialsTableModel(), new RefiningPileTableModel(),
                new RefiningYieldsTableModel(), new ShoppingListTableModel(), new SpawnsTableModel(),
                new SpawnTableModel(),
                StandingsTableModel.factionsAndCorporations(), StandingsTableModel.agents(),
                new TransactionsTableModel());

        for (ColumnTableModel<?> model : models) {
            for (ColumnDef<?> column : model.columns()) {
                String where = model.getClass().getSimpleName() + "." + column.key();
                assertFalse(column.description() == null || column.description().isBlank(), where);
                assertTrue(column.description().chars().allMatch(c -> c < 128), where);
            }
        }
    }
}
