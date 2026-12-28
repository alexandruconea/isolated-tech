package com.evefarm.service;

import com.evefarm.model.BlueprintChoice;
import com.evefarm.model.BlueprintRow;
import com.evefarm.model.IndustryActivity;
import com.evefarm.model.InventionSource;
import com.evefarm.model.SellingFees;
import com.evefarm.model.TechLevel;
import com.evefarm.model.TradeHub;
import com.evefarm.model.TypeQuantity;
import com.evefarm.service.BuildRankingService.Ranked;
import com.evefarm.service.BuildRankingService.Source;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BuildRankingServiceTest {

    private static final int RIFTER_BLUEPRINT = 691;
    private static final int FUEL_BLOCK_BLUEPRINT = 4313;
    private static final int REACTION_FORMULA = 46166;
    private static final int RIFTER = 587;
    private static final int JAGUAR_BLUEPRINT = 11401;
    private static final int JAGUAR = 11400;
    private static final int GILA_BLUEPRINT = 17716;
    private static final int GILA = 17715;
    private static final int BROKEN_BLUEPRINT = 5;
    private static final int TRITANIUM = 34;

    private final IndustryCatalogService catalog = mock(IndustryCatalogService.class);
    private final PriceService prices = mock(PriceService.class);
    private final BlueprintService blueprints = mock(BlueprintService.class);
    private final CorporationService corporations = mock(CorporationService.class);
    private final MarketHistoryService history = mock(MarketHistoryService.class);
    private final List<BlueprintChoice> choices = new ArrayList<>();

    private static BlueprintRow blueprint(String owner, int typeId, int quantity, int me, int te, int runs) {
        return new BlueprintRow(1, owner, typeId * 10L + me, typeId, "Blueprint " + typeId, "", quantity, me, te,
                runs, "Jita", null, "Hangar", false);
    }

    private static Ranked ranked(int productId, double iskPerHour, boolean canBuild, String category,
                                 String metaGroup) {
        return new Ranked(new BlueprintChoice(productId * 10, "Item " + productId, "Group", category, metaGroup),
                null, Source.RESEARCHED, 10, 20, productId, "Item " + productId, 1, 1_000_000, 100_000, iskPerHour,
                Duration.ofHours(1), canBuild, null);
    }

    @Test
    void eachBlueprintTypeIsRankedOnceWithTheBestOneYouHave() {
        BlueprintRow copy = blueprint("Malpais Legate", RIFTER_BLUEPRINT, -2, 8, 16, 10);
        BlueprintRow original = blueprint("Isolated Tech [ISOTE]", RIFTER_BLUEPRINT, -1, 10, 20, -1);
        BlueprintRow fuel = blueprint("Sabina Preda", FUEL_BLOCK_BLUEPRINT, -1, 10, 20, -1);
        BlueprintRow formula = blueprint("Sabina Preda", REACTION_FORMULA, -1, 0, 0, -1);

        List<BlueprintRow> best = BuildRankingService.bestOfEachType(List.of(copy, fuel, original, formula),
                Set.of(RIFTER_BLUEPRINT, FUEL_BLOCK_BLUEPRINT));

        assertEquals(List.of(original, fuel), best, "a reaction formula isn't built in the Calculator");
    }

    @Test
    void whatYourCharacterCanBuildComesFirstThenTheMostIskPerHour() {
        List<Ranked> ordered = BuildRankingService.ordered(List.of(ranked(1, 5_000_000, true, "Ship", "Tech I"),
                ranked(2, 50_000_000, false, "Ship", "Tech I"), ranked(3, 9_000_000, true, "Ship", "Tech I")));

        assertEquals(List.of(3, 1, 2), ordered.stream().map(Ranked::productId).toList());
    }

    @Test
    void theRankingIsFilteredByTechLevelAndCategory() {
        List<Ranked> ranked = List.of(ranked(1, 1, true, "Ship", "Tech I"), ranked(2, 1, true, "Ship", "Tech II"),
                ranked(3, 1, true, "Charge", "Tech I"), ranked(4, 1, true, "Module", "Faction"),
                ranked(5, 1, true, "Module", null));

        assertEquals(List.of(1, 3, 5), ids(BuildRankingService.filtered(ranked, EnumSet.of(TechLevel.TECH_I), null)),
                "an item without a meta group counts as T1");
        assertEquals(List.of(1, 2), ids(BuildRankingService.filtered(ranked,
                EnumSet.of(TechLevel.TECH_I, TechLevel.TECH_II), "Ship")));
        assertEquals(List.of(4), ids(BuildRankingService.filtered(ranked, EnumSet.of(TechLevel.FACTION), "Module")));
        assertEquals(List.of("Charge", "Module", "Ship"), BuildRankingService.categories(ranked));
    }

    @Test
    void theMarginIsTheProfitOverTheCost() {
        assertEquals(0.1, ranked(1, 1, true, "Ship", "Tech I").margin(), 1e-12);
        assertNull(new Ranked(new BlueprintChoice(1, "Item", "Group", null, null), null, Source.COPY, 0, 0, 1, "Item",
                1, 0, 0, 0, Duration.ZERO, true, null).margin());
    }

    @Test
    void metaGroupsAreSortedIntoTheTechLevelsYouChooseFrom() {
        assertEquals(TechLevel.TECH_I, TechLevel.of("Structure Tech I"));
        assertEquals(TechLevel.TECH_II, TechLevel.of("Tech II"));
        assertEquals(TechLevel.TECH_III, TechLevel.of("Tech III"));
        assertEquals(TechLevel.FACTION, TechLevel.of("Structure Faction"));
        assertEquals(TechLevel.STORYLINE, TechLevel.of("Storyline"));
        assertEquals(TechLevel.OTHER, TechLevel.of("Officer"));
        assertEquals(TechLevel.TECH_I, TechLevel.of(null));
    }

    private BuildRankingService ranking() {
        SellingFeesService selling = mock(SellingFeesService.class);
        when(selling.sellerHubFees()).thenReturn(Map.of(TradeHub.JITA, new SellingFees("Varlax", 0.04, 0.02)));
        IndustryService industry = new IndustryService(catalog, mock(IndustryMarketService.class), prices,
                mock(SkillService.class), mock(AssetService.class), selling);
        return new BuildRankingService(industry, catalog, blueprints, corporations, history, prices);
    }

    private void canMake(int blueprintId, int productId, String name, String metaGroup) {
        choices.add(new BlueprintChoice(blueprintId, name, "Frigate", "Ship", metaGroup));
        when(catalog.activity(blueprintId, IndustryActivity.MANUFACTURING)).thenReturn(Optional.of(
                new IndustryActivity(blueprintId, IndustryActivity.MANUFACTURING, 6_000,
                        List.of(new TypeQuantity(TRITANIUM, 1_000)), List.of(new TypeQuantity(productId, 1)), Map.of(),
                        List.of())));
        when(catalog.manufacturingChoices()).thenReturn(choices);
    }

    private static IndustryService.Settings settings() {
        return new IndustryService.Settings(0, null, 1, 0, 0, false, "Jita", IndustryCalculator.Structure.NPC_STATION,
                List.of(), IndustryCalculator.Structure.ATHANOR, List.of(), 0, 0.02, BuildPlanner.Mode.BUY, 0, 0,
                Map.of(), BuildPlanner.Surplus.KEEP, IndustryService.Stock.NONE);
    }

    @Test
    void everyBlueprintIsWorkedOutTheWayYouWouldGetIt() {
        canMake(RIFTER_BLUEPRINT, RIFTER, "Rifter", "Tech I");
        canMake(JAGUAR_BLUEPRINT, JAGUAR, "Jaguar", "Tech II");
        canMake(GILA_BLUEPRINT, GILA, "Gila", "Faction");
        canMake(FUEL_BLOCK_BLUEPRINT, 4247, "Helium Fuel Block", "Tech I");
        InventionSource source = new InventionSource(RIFTER_BLUEPRINT, "Rifter Blueprint", false);
        when(catalog.inventionSources(JAGUAR_BLUEPRINT)).thenReturn(List.of(source));
        when(catalog.activity(RIFTER_BLUEPRINT, IndustryActivity.INVENTION)).thenReturn(Optional.of(
                new IndustryActivity(RIFTER_BLUEPRINT, IndustryActivity.INVENTION, 60, List.of(),
                        List.of(new TypeQuantity(JAGUAR_BLUEPRINT, 1)), Map.of(JAGUAR_BLUEPRINT, 0.3), List.of())));
        when(corporations.blueprintRows()).thenReturn(List.of(
                blueprint("Isolated Tech [ISOTE]", FUEL_BLOCK_BLUEPRINT, -1, 9, 18, -1)));
        when(prices.getUnitPrices()).thenReturn(Map.of(TRITANIUM, 5.0, RIFTER, 1_000_000.0, JAGUAR, 30_000_000.0,
                GILA, 200_000_000.0));
        List<String> progress = new ArrayList<>();

        List<Ranked> ranked = ranking().rank(settings(), true, (done, total) -> progress.add(done + "/" + total));

        assertEquals(List.of("GILA COPY 0/0", "JAGUAR INVENTED 2/4", "RIFTER RESEARCHED 10/20", "FUEL OWNED 9/18"),
                ranked.stream().map(row -> Map.of(GILA, "GILA", JAGUAR, "JAGUAR", RIFTER, "RIFTER", 4247, "FUEL")
                        .get(row.productId()) + " " + row.source() + " " + row.me() + "/" + row.te()).toList());
        assertEquals(List.of("1/4", "2/4", "3/4", "4/4"), progress);
        verify(prices).ensureFreshPrices(Set.of(TRITANIUM, RIFTER, JAGUAR, GILA, 4247));
    }

    @Test
    void onlyYourBlueprintsAreRankedWhenYouAskForThem() {
        canMake(RIFTER_BLUEPRINT, RIFTER, "Rifter", "Tech I");
        canMake(GILA_BLUEPRINT, GILA, "Gila", "Faction");
        when(blueprints.getBlueprintRows()).thenReturn(List.of(
                blueprint("Malpais Legate", RIFTER_BLUEPRINT, -1, 10, 20, -1),
                blueprint("Malpais Legate", REACTION_FORMULA, -1, 0, 0, -1)));

        List<Ranked> ranked = ranking().rank(settings(), false, (done, total) -> {
        });

        assertEquals(List.of(RIFTER), ids(ranked));
        assertEquals("Malpais Legate", ranked.getFirst().owned().ownerName());
    }

    @Test
    void aBlueprintThatCannotBeWorkedOutIsLeftOutOfTheRanking() {
        canMake(RIFTER_BLUEPRINT, RIFTER, "Rifter", "Tech I");
        canMake(BROKEN_BLUEPRINT, 6, "Broken", "Tech I");
        when(catalog.activity(BROKEN_BLUEPRINT, IndustryActivity.MANUFACTURING)).thenReturn(Optional.empty());

        try (LogLines log = new LogLines(BuildRankingService.class.getName())) {
            assertEquals(List.of(RIFTER), ids(ranking().rank(settings(), true, (done, total) -> {
            })));
            assertEquals(List.of("WARNING: Couldn't work out Broken: Unknown blueprint"), log.all());
        }
    }

    @Test
    void whatIsSoldPerDayComesFromTheMarketHistory() {
        when(history.dailyVolumes(List.of(RIFTER))).thenReturn(Map.of(RIFTER, 12.5));

        assertEquals(Map.of(RIFTER, 12.5), ranking().soldPerDay(List.of(RIFTER)));
        assertEquals(12.5, ranked(RIFTER, 1, true, "Ship", "Tech I").withSoldPerDay(12.5).soldPerDay());
    }

    private static List<Integer> ids(List<Ranked> ranked) {
        return ranked.stream().map(Ranked::productId).toList();
    }
}
