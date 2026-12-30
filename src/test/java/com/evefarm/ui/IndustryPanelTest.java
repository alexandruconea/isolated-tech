package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.model.BlueprintChoice;
import com.evefarm.model.BlueprintRow;
import com.evefarm.model.Decryptor;
import com.evefarm.model.IndustryActivity;
import com.evefarm.model.InventionSource;
import com.evefarm.model.ItemKind;
import com.evefarm.model.SellingFees;
import com.evefarm.model.SkillRequirement;
import com.evefarm.model.SolarSystem;
import com.evefarm.model.StructureRig;
import com.evefarm.model.TradeHub;
import com.evefarm.model.TypeQuantity;
import com.evefarm.service.AssetService;
import com.evefarm.service.BlueprintService;
import com.evefarm.service.BuildPlanner;
import com.evefarm.service.IndustryCalculator.Structure;
import com.evefarm.service.IndustryCatalogService;
import com.evefarm.service.IndustryMarketService;
import com.evefarm.service.IndustryService;
import com.evefarm.service.IndustryService.Settings;
import com.evefarm.service.IndustryService.Stock;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PriceService;
import com.evefarm.service.SellingFeesService;
import com.evefarm.service.SkillService;
import com.evefarm.service.StructureRigs;
import com.evefarm.service.TradeHubService;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IndustryPanelTest {

    private static final long PILOT = 2_124_165_849L;
    private static final int RIFTER_BLUEPRINT = 691;
    private static final int RIFTER = 587;
    private static final int JAGUAR_BLUEPRINT = 11401;
    private static final int JAGUAR = 11400;
    private static final int TRITANIUM = 34;
    private static final int PYERITE = 35;
    private static final int PLATES = 25605;
    private static final int DATACORE = 20410;
    private static final Decryptor ACCELERANT = new Decryptor(34201, "Accelerant Decryptor", 1.2, 2, 10, 1);
    private static final SolarSystem JITA = new SolarSystem(30000142L, "Jita", 0.9459, "The Forge");
    private static final SolarSystem TAMA = new SolarSystem(30002813L, "Tama", 0.3, "The Citadel");
    private static final StructureRig SMALL_SHIPS = StructureRigs.byId(37155).orElseThrow();
    private static final StructureRig REACTOR = StructureRigs.fitting(Structure.TATARA).getFirst();
    private static final BlueprintChoice RIFTERS =
            new BlueprintChoice(RIFTER_BLUEPRINT, "Rifter", "Frigate", "Ship", "Tech I");
    private static final BlueprintChoice JAGUARS =
            new BlueprintChoice(JAGUAR_BLUEPRINT, "Jaguar", "Assault Frigate", "Ship", "Tech II");
    private static final Map<Integer, String> NAMES = Map.of(RIFTER, "Rifter", JAGUAR, "Jaguar", TRITANIUM,
            "Tritanium", PYERITE, "Pyerite", PLATES, "Armor Plates", DATACORE, "Datacore");

    private final Database database = new Database(":memory:");
    private final List<Settings> calculated = new CopyOnWriteArrayList<>();
    private final List<BlueprintRow> owned = new ArrayList<>();
    private SettingsDao settings;
    private TradeHubService markets;
    private IndustryPanel page;

    @AfterEach
    void closeDatabase() {
        database.close();
    }

    private void open(Map<String, String> saved) throws Exception {
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, "Varlax", List.of(), null);
        IndustryService industry = new IndustryService(madeUp(mock(IndustryCatalogService.class)),
                mock(IndustryMarketService.class), madeUpPrices(), mock(SkillService.class), mock(AssetService.class),
                sellerAtLevelFour());
        try (MockedConstruction<EsiHttpClient> ignoredClient = mockConstruction(EsiHttpClient.class);
             MockedConstruction<ItemIconService> ignoredIcons = mockConstruction(ItemIconService.class);
             MockedConstruction<BlueprintService> ignoredBlueprints = mockConstruction(BlueprintService.class,
                     (blueprints, context) -> when(blueprints.getBlueprintRows()).thenReturn(owned));
             MockedConstruction<IndustryCatalogService> ignoredCatalog = mockConstruction(IndustryCatalogService.class,
                     (catalog, context) -> madeUp(catalog));
             MockedConstruction<TradeHubService> ignoredHubs = mockConstruction(TradeHubService.class,
                     (hubs, context) -> when(hubs.markets(anyInt(), any())).thenReturn(List.of(
                             market(TradeHub.JITA, 400_000), market(TradeHub.AMARR, 500_000))));
             MockedConstruction<IndustryService> ignoredIndustry = mockConstruction(IndustryService.class,
                     (service, context) -> when(service.calculate(any())).thenAnswer(call -> {
                         calculated.add(call.getArgument(0));
                         return industry.calculate(call.getArgument(0));
                     }))) {
            AppContext context = new AppContext(database);
            settings = context.settingsDao;
            markets = context.tradeHubService;
            saved.forEach(settings::set);
            inTheWindow(() -> {
                page = new IndustryPanel(context, 10);
                page.onFirstShown();
                return null;
            });
        }
    }

    private void openWith(BlueprintChoice blueprint) throws Exception {
        open(Map.of(SettingsDao.INDUSTRY_BLUEPRINT, String.valueOf(blueprint.blueprintId())));
        untilCalculated(1);
    }

    private static IndustryCatalogService madeUp(IndustryCatalogService catalog) {
        when(catalog.manufacturingChoices()).thenReturn(List.of(JAGUARS, RIFTERS));
        when(catalog.findSystem("Jita")).thenReturn(Optional.of(JITA));
        when(catalog.findSystem("Tama")).thenReturn(Optional.of(TAMA));
        when(catalog.names(any())).thenReturn(NAMES);
        when(catalog.kind(RIFTER)).thenReturn(Optional.of(new ItemKind(25, 6)));
        when(catalog.decryptors()).thenReturn(List.of(ACCELERANT));
        IndustryActivity plates = manufacturing(1, PLATES, new TypeQuantity(PYERITE, 100));
        when(catalog.producedBy(PLATES)).thenReturn(Optional.of(plates));
        when(catalog.activity(RIFTER_BLUEPRINT, IndustryActivity.MANUFACTURING)).thenReturn(Optional.of(manufacturing(
                RIFTER_BLUEPRINT, RIFTER, new TypeQuantity(TRITANIUM, 32_000), new TypeQuantity(PLATES, 2))));
        when(catalog.activity(JAGUAR_BLUEPRINT, IndustryActivity.MANUFACTURING)).thenReturn(Optional.of(manufacturing(
                JAGUAR_BLUEPRINT, JAGUAR, new TypeQuantity(PLATES, 40))));
        when(catalog.inventionSources(JAGUAR_BLUEPRINT)).thenReturn(List.of(new InventionSource(RIFTER_BLUEPRINT,
                "Rifter Blueprint", false)));
        when(catalog.activity(RIFTER_BLUEPRINT, IndustryActivity.INVENTION)).thenReturn(Optional.of(
                new IndustryActivity(RIFTER_BLUEPRINT, IndustryActivity.INVENTION, 60_000,
                        List.of(new TypeQuantity(DATACORE, 8)), List.of(new TypeQuantity(JAGUAR_BLUEPRINT, 10)),
                        Map.of(JAGUAR_BLUEPRINT, 0.34), List.of(new SkillRequirement(3394, 1),
                        new SkillRequirement(21790, 1)))));
        return catalog;
    }

    private static IndustryActivity manufacturing(int blueprintId, int productId, TypeQuantity... materials) {
        return new IndustryActivity(blueprintId, IndustryActivity.MANUFACTURING, 6_000, Arrays.asList(materials),
                List.of(new TypeQuantity(productId, 1)), Map.of(), List.of());
    }

    private static PriceService madeUpPrices() {
        PriceService prices = mock(PriceService.class);
        when(prices.getUnitPrices()).thenReturn(Map.of(TRITANIUM, 4.0, PYERITE, 12.0, PLATES, 5_000.0, RIFTER,
                500_000.0, JAGUAR, 40_000_000.0, DATACORE, 100_000.0, ACCELERANT.typeId(), 1_000_000.0));
        return prices;
    }

    private static SellingFeesService sellerAtLevelFour() {
        SellingFeesService selling = mock(SellingFeesService.class);
        when(selling.sellerHubFees()).thenReturn(Arrays.stream(TradeHub.values()).collect(Collectors.toMap(
                hub -> hub, hub -> new SellingFees("Seller", 0.042, 0.018))));
        return selling;
    }

    private static TradeHubService.Market market(TradeHub hub, double price) {
        return new TradeHubService.Market(hub, List.of(new MarketOrderDto(1, RIFTER, 100, 100, price, false, null,
                null, hub.stationId(), null, 90, "region", null, null, null, false, null)), Map.of(), 30.0, 0, null);
    }

    private void untilCalculated(int times) throws Exception {
        Parts.until(() -> calculated.size() >= times && !Parts.texts(page).contains("Calculating..."),
                () -> calculated.size() + " times: " + Parts.texts(page));
        assertEquals(times, calculated.size());
    }

    private void change(Runnable what) throws Exception {
        int before = calculated.size();
        inTheWindow(() -> {
            what.run();
            return null;
        });
        untilCalculated(before + 1);
    }

    private <T extends Component> T after(String label, Class<T> type) {
        List<Component> parts = Parts.all(page, Component.class);
        int at = IntStream.range(0, parts.size())
                .filter(i -> parts.get(i) instanceof JLabel text && label.equals(text.getText())).findFirst()
                .orElseThrow(() -> new AssertionError("Nothing is called " + label));
        return parts.stream().skip(at).filter(type::isInstance).map(type::cast).findFirst().orElseThrow();
    }

    private JSpinner numberAbout(String tip) {
        return Parts.all(page, JSpinner.class).stream().filter(spinner -> tip.equals(spinner.getToolTipText()))
                .findFirst().orElseThrow();
    }

    private String meAndTe() {
        return after("ME", JSpinner.class).getValue() + " " + after("TE", JSpinner.class).getValue();
    }

    private void choose(String label, Object value) {
        after(label, JComboBox.class).setSelectedItem(value);
    }

    private JTabbedPane tabs() {
        return Parts.all(page, JTabbedPane.class).getFirst();
    }

    private List<String> tabNames() {
        return IntStream.range(0, tabs().getTabCount()).mapToObj(tabs()::getTitleAt).toList();
    }

    private JTable table(String tab) {
        return Parts.all((Container) tabs().getComponentAt(tabs().indexOfTab(tab)), JTable.class).getFirst();
    }

    @Test
    void whatYouSavedIsUsedAgain() throws Exception {
        open(Map.ofEntries(Map.entry(SettingsDao.INDUSTRY_BLUEPRINT, String.valueOf(RIFTER_BLUEPRINT)),
                Map.entry(SettingsDao.INDUSTRY_SYSTEM, "Tama"),
                Map.entry(SettingsDao.INDUSTRY_STRUCTURE, "RAITARU"),
                Map.entry(SettingsDao.INDUSTRY_RIGS + "RAITARU", StructureRigs.format(List.of(SMALL_SHIPS))),
                Map.entry(SettingsDao.INDUSTRY_REFINERY, "TATARA"),
                Map.entry(SettingsDao.INDUSTRY_RIGS + "TATARA", StructureRigs.format(List.of(REACTOR))),
                Map.entry(SettingsDao.INDUSTRY_FACILITY_TAX, "2.5"),
                Map.entry(SettingsDao.INDUSTRY_BROKER_FEE_TYPED, "true"),
                Map.entry(SettingsDao.INDUSTRY_BROKER_FEE, "1.2"),
                Map.entry(SettingsDao.INDUSTRY_BUILD_COMPONENTS, "ALL"),
                Map.entry(SettingsDao.INDUSTRY_COMPONENT_ME, "8"),
                Map.entry(SettingsDao.INDUSTRY_COMPONENT_TE, "16"),
                Map.entry(SettingsDao.INDUSTRY_SURPLUS, "SELL"),
                Map.entry(SettingsDao.INDUSTRY_STOCK, "ANYWHERE")));
        untilCalculated(1);

        assertEquals(List.of(new Settings(RIFTER_BLUEPRINT, PILOT, 1, 0, 0, true, "Tama", Structure.RAITARU,
                List.of(SMALL_SHIPS), Structure.TATARA, List.of(REACTOR), 2.5 / 100, 1.2 / 100, BuildPlanner.Mode.ALL,
                8, 16, Map.of(), BuildPlanner.Surplus.SELL, Stock.ANYWHERE)), calculated);
        assertEquals(new Settings(0, PILOT, 1, 0, 0, false, "Tama", Structure.RAITARU, List.of(SMALL_SHIPS),
                Structure.TATARA, List.of(REACTOR), 2.5 / 100, 1.2 / 100, BuildPlanner.Mode.ALL, 8, 16, Map.of(),
                BuildPlanner.Surplus.SELL, Stock.NONE), inTheWindow(page::rankingSettings));
        assertTrue(Parts.texts(page).contains("0.3  ·  cost index 0.00%"), () -> Parts.texts(page).toString());
        assertEquals("1 fitted, 1 used", after("Rigs", JButton.class).getText());
        assertEquals("Tatara, 1 rig", after("Reactions in", JButton.class).getText());
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void theResultIsInTwoColumnsOnlyWhereTheyFit() throws Exception {
        openWith(RIFTERS);
        Scale.drawnElsewhere(page);
        JComponent card = (JComponent) SwingUtilities.getAncestorOfClass(CardPanel.class, after("Makes", JLabel.class));
        for (int width = 200; width < 3000 && inTheWindow(() -> columnsOf(card)) < 2; width += 20) {
            int wider = width;
            runInTheWindow(() -> card.setSize(wider, 300));
        }
        assertEquals(2, columnsOf(card));

        ScaledLook.scale(200);
        assertEquals(1, columnsOf(card));
        ScaledLook.scale(100);
        assertEquals(2, columnsOf(card));
    }

    private int columnsOf(JComponent card) {
        return Parts.all(card, JPanel.class).stream().map(Container::getLayout).filter(GridLayout.class::isInstance)
                .mapToInt(layout -> ((GridLayout) layout).getColumns()).sum();
    }

    @Test
    void savedNumbersOutOfRangeAndTheOldAnswerForComponentsAreUnderstood() throws Exception {
        open(Map.of(SettingsDao.INDUSTRY_BLUEPRINT, String.valueOf(RIFTER_BLUEPRINT),
                SettingsDao.INDUSTRY_FACILITY_TAX, "900", SettingsDao.INDUSTRY_COMPONENT_ME, "99",
                SettingsDao.INDUSTRY_COMPONENT_TE, "-4", SettingsDao.INDUSTRY_BUILD_COMPONENTS, "false",
                SettingsDao.INDUSTRY_REFINERY, "RAITARU"));
        untilCalculated(1);

        assertEquals(new Settings(RIFTER_BLUEPRINT, PILOT, 1, 0, 0, true, "Jita", Structure.NPC_STATION, List.of(),
                Structure.ATHANOR, List.of(), 1, null, BuildPlanner.Mode.BUY, 10, 0, Map.of(),
                BuildPlanner.Surplus.KEEP, Stock.NONE), calculated.getFirst());
    }

    @Test
    void whatYouChangeIsCalculatedOnceAndSaved() throws Exception {
        openWith(RIFTERS);

        change(() -> {
            after("Runs", JSpinner.class).setValue(3);
            after("ME", JSpinner.class).setValue(7);
            after("TE", JSpinner.class).setValue(14);
            choose("Components", BuildPlanner.Mode.ALL);
            choose("Stock", Stock.SYSTEM);
            after("System", JTextField.class).setText("Tama");
            choose("Built in", Structure.AZBEL);
            after("Facility tax %", JSpinner.class).setValue(1.5);
            numberAbout("The ME of your component blueprints").setValue(9);
            numberAbout("The TE of your component blueprints").setValue(18);
            choose("   Surplus", BuildPlanner.Surplus.WASTE);
        });

        assertEquals(new Settings(RIFTER_BLUEPRINT, PILOT, 3, 7, 14, true, "Tama", Structure.AZBEL, List.of(),
                Structure.ATHANOR, List.of(), 1.5 / 100, null, BuildPlanner.Mode.ALL, 9, 18, Map.of(),
                BuildPlanner.Surplus.WASTE, Stock.SYSTEM), calculated.getLast());
        assertEquals(List.of("Tama", "AZBEL", "1.5", "ALL", "SYSTEM", "9", "18", "WASTE"),
                List.of(SettingsDao.INDUSTRY_SYSTEM, SettingsDao.INDUSTRY_STRUCTURE,
                                SettingsDao.INDUSTRY_FACILITY_TAX, SettingsDao.INDUSTRY_BUILD_COMPONENTS,
                                SettingsDao.INDUSTRY_STOCK, SettingsDao.INDUSTRY_COMPONENT_ME,
                                SettingsDao.INDUSTRY_COMPONENT_TE, SettingsDao.INDUSTRY_SURPLUS).stream()
                        .map(key -> settings.getOrDefault(key, "")).toList());
    }

    @Test
    void anNpcStationHasNeitherRigsNorATaxOfItsOwn() throws Exception {
        openWith(RIFTERS);

        assertFalse(after("Facility tax %", JSpinner.class).isEnabled());
        assertFalse(after("Rigs", JButton.class).isEnabled());

        change(() -> choose("Built in", Structure.RAITARU));

        assertTrue(after("Facility tax %", JSpinner.class).isEnabled());
        assertTrue(after("Rigs", JButton.class).isEnabled());
    }

    @Test
    void theBrokerFeeIsTheSellersUntilYouTypeAnother() throws Exception {
        openWith(RIFTERS);
        JSpinner brokerFee = after("Broker fee %", JSpinner.class);
        assertEquals(1.8, brokerFee.getValue(), "the seller's in Jita");
        assertNull(calculated.getLast().brokerFee());
        assertTrue(Parts.texts(page).containsAll(List.of("Seller", "4.20%")), () -> Parts.texts(page).toString());

        change(() -> brokerFee.setValue(1.0));

        assertEquals(0.01, calculated.getLast().brokerFee());
        assertEquals("true", settings.getOrDefault(SettingsDao.INDUSTRY_BROKER_FEE_TYPED, ""));
        assertEquals("1.0", settings.getOrDefault(SettingsDao.INDUSTRY_BROKER_FEE, ""));

        change(() -> after("Selling", JButton.class).doClick());

        assertNull(calculated.getLast().brokerFee());
        assertEquals(1.8, brokerFee.getValue());
        assertFalse(after("Selling", JButton.class).isVisible());
        assertEquals("false", settings.getOrDefault(SettingsDao.INDUSTRY_BROKER_FEE_TYPED, ""));
    }

    @Test
    void theTabsShowWhatToBuildAndWhatToBuyAndYouCanChangeTheAnswer() throws Exception {
        openWith(RIFTERS);

        assertEquals(List.of("Materials", "Build or buy", "Chain", "Shopping list", "Markets"), tabNames());
        assertEquals(List.of("Tritanium", "Armor Plates"), Parts.column(table("Materials"), "Material"));
        assertEquals(List.of("", "Build"), Parts.column(table("Materials"), "Source"));
        assertEquals(List.of("true"), Parts.column(table("Build or buy"), "Build"));
        assertEquals(List.of("Tritanium", "Pyerite"), Parts.column(table("Shopping list"), "Item"));
        assertEquals(List.of("Armor Plates", "Rifter"), Parts.column(table("Chain"), "Item"));

        change(() -> table("Build or buy").setValueAt(false, 0, 0));

        assertEquals(Map.of(PLATES, false), calculated.getLast().buildChoices());
        assertEquals(List.of("", "Buy"), Parts.column(table("Materials"), "Source"));
        assertEquals(List.of("Tritanium", "Armor Plates"), Parts.column(table("Shopping list"), "Item"));
        assertEquals(List.of("Rifter"), Parts.column(table("Chain"), "Item"));

        change(() -> choose("Components", BuildPlanner.Mode.ALL));

        assertEquals(Map.of(), calculated.getLast().buildChoices(), "a new way for all of them starts afresh");
    }

    @Test
    void theShoppingListIsCopiedForMultibuy() throws Exception {
        openWith(RIFTERS);

        inTheWindow(() -> {
            try (MockedStatic<ClipboardText> clipboard = mockStatic(ClipboardText.class)) {
                clipboard.when(() -> ClipboardText.copy(any(Component.class), anyString())).thenReturn(true);
                Parts.button(page, "Copy for Multibuy").doClick();
                clipboard.verify(() -> ClipboardText.copy(any(Component.class),
                        eq("Tritanium\t32000\nPyerite\t180\n")));
            }
            return null;
        });

        assertTrue(Parts.texts(page).contains("Copied 2 items of the shopping list - paste them into Multibuy in EVE."),
                () -> Parts.texts(page).toString());
    }

    @Test
    void anInventedBlueprintShowsWhatEveryDecryptorGives() throws Exception {
        openWith(JAGUARS);

        assertEquals(List.of("Materials", "Build or buy", "Chain", "Shopping list", "Invention", "Markets"),
                tabNames());
        assertEquals(List.of("2", "4"), Parts.column(table("Invention"), "ME"));
        assertEquals(0, table("Invention").getSelectedRow(), "the most profitable one is chosen");
        assertEquals(List.of("40"), Parts.column(table("Materials"), "Quantity"));
        assertEquals("2 4", meAndTe());
        assertFalse(after("ME", JSpinner.class).isEnabled(), "invention decides it");

        inTheWindow(() -> {
            table("Invention").setRowSelectionInterval(1, 1);
            return null;
        });

        assertEquals(List.of("39"), Parts.column(table("Materials"), "Quantity"));
        assertEquals("4 14", meAndTe());

        change(() -> Parts.all(page, JCheckBox.class).getFirst().doClick());

        assertFalse(tabNames().contains("Invention"));
        assertFalse(calculated.getLast().includeInvention());
        assertEquals("0 0", meAndTe());
        assertTrue(after("ME", JSpinner.class).isEnabled());
    }

    @Test
    void theMarketsAreReadWhenYouOpenThemAndNotAgainForTheSameJob() throws Exception {
        openWith(RIFTERS);

        inTheWindow(() -> {
            tabs().setSelectedIndex(tabs().indexOfTab("Markets"));
            return null;
        });
        Parts.until(() -> table("Markets").getRowCount() == 2, () -> Parts.texts(page));

        assertTrue(Parts.texts(page).stream().anyMatch(text -> text.startsWith("Best: Amarr, with a sell order: ")),
                () -> Parts.texts(page).toString());
        change(() -> after("Runs", JSpinner.class).setValue(2));
        verify(markets, times(1)).markets(RIFTER, JITA.systemId());
    }

    @Test
    void yourOwnBlueprintGivesItsMeAndTe() throws Exception {
        owned.add(new BlueprintRow(PILOT, "Varlax", 1, RIFTER_BLUEPRINT, "Rifter Blueprint", "Frigate Blueprint", -1,
                9, 18, -1, "Jita IV - Moon 4", null, "Hangar", false));

        open(Map.of(SettingsDao.INDUSTRY_BLUEPRINT, String.valueOf(RIFTER_BLUEPRINT)));

        Parts.until(() -> !calculated.isEmpty() && calculated.getLast().me() == 9 && "9 18".equals(meAndTe()),
                () -> calculated);
        assertEquals(18, calculated.getLast().te());
        assertTrue(Parts.texts(page).contains("Varlax: original, ME 9, TE 18"), () -> Parts.texts(page).toString());
    }

    @Test
    void aBlueprintOpenedFromAnotherPageIsRemembered() throws Exception {
        open(Map.of());
        assertTrue(calculated.isEmpty(), "nothing to calculate without a blueprint");

        change(() -> page.open(RIFTER_BLUEPRINT, false, 6, 12));

        assertEquals(List.of(RIFTER_BLUEPRINT, 6, 12, false), List.of(calculated.getLast().blueprintId(),
                calculated.getLast().me(), calculated.getLast().te(), calculated.getLast().includeInvention()));
        assertEquals(String.valueOf(RIFTER_BLUEPRINT), settings.getOrDefault(SettingsDao.INDUSTRY_BLUEPRINT, ""));
    }
}
