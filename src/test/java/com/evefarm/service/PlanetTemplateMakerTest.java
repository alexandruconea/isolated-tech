package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ColonyDesign.Job;
import com.evefarm.service.ColonyDesign.Site;
import com.evefarm.service.PlanetTemplateWork.Flow;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.evefarm.model.PlanetBuilding.ADVANCED_FACTORY;
import static com.evefarm.model.PlanetBuilding.BASIC_FACTORY;
import static com.evefarm.model.PlanetBuilding.EXTRACTOR;
import static com.evefarm.model.PlanetBuilding.HIGH_TECH_FACTORY;
import static com.evefarm.model.PlanetBuilding.LAUNCHPAD;
import static com.evefarm.model.PlanetBuilding.STORAGE;
import static com.evefarm.service.PlanetFixtures.AQUEOUS_LIQUIDS;
import static com.evefarm.service.PlanetFixtures.COOLANT;
import static com.evefarm.service.PlanetFixtures.ELECTROLYTES;
import static com.evefarm.service.PlanetFixtures.WATER;
import static com.evefarm.service.PlanetTemplateFixtures.CHAINS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetTemplateMakerTest {

    private static final double LEAST_APART = 0.012;
    private static final int MOST_STOPS = 5;
    private static final double LINK_CAPACITY = 1_250;

    private final PlanetTemplateMaker maker = new PlanetTemplateMaker(CHAINS);

    private static Site site(CommandCenter commandCenter, int radiusKm, double perHead, int days) {
        return new Site(commandCenter, radiusKm, perHead, days * PlanetPlan.HOURS_PER_DAY);
    }

    private PlanetTemplateWork make(String product, PlanetType type, Site site) {
        return maker.make(PlanetFixtures.typeId(PlanetTemplateFixtures.CATALOG, product), type, site);
    }

    @Test
    void thereIsOneForEveryProduct() {
        Map<PlanetTier, Long> counts = maker.products().stream()
                .collect(Collectors.groupingBy(item -> CHAINS.tier(item.typeId()), Collectors.counting()));

        assertEquals(Map.of(PlanetTier.P1, 15L, PlanetTier.P2, 24L, PlanetTier.P3, 21L, PlanetTier.P4, 8L), counts);
        assertEquals(List.of(), new PlanetTemplateMaker(PlanetPlanService.Situation.NOTHING.chains()).products());
    }

    @Test
    void theyAreMadeWhereTheyCanBe() {
        assertTrue(maker.isMadeOn(WATER, PlanetType.GAS));
        assertFalse(maker.isMadeOn(WATER, PlanetType.LAVA), "without Aqueous Liquids");
        assertTrue(maker.isMadeOn(COOLANT, PlanetType.LAVA));
        int mostAdvanced = CHAINS.items(PlanetTier.P4).getFirst().typeId();
        assertEquals(List.of(PlanetType.BARREN, PlanetType.TEMPERATE), Arrays.stream(PlanetType.values())
                .filter(type -> maker.isMadeOn(mostAdvanced, type)).toList());
        assertNull(new PlanetTemplateMaker(new PlanetChains(PlanetFixtures.catalog())).usualPlanet(COOLANT),
                "a catalog without the factory");
    }

    @Test
    void factoriesStandAroundTheLaunchpadThatFeedsThem() {
        PlanetTemplateWork work = make("Coolant", PlanetType.LAVA, site(CommandCenter.LEVEL_5, 4_000, 0, 1));
        PlanetTemplate template = work.template();

        assertEquals(Set.of(LAUNCHPAD, ADVANCED_FACTORY), work.counts().keySet());
        assertEquals("Coolant - Level V", template.comment());
        assertEquals(5, template.commandCenterLevel());
        assertEquals("Lava Launchpad", CHAINS.name(template.buildings().getFirst().typeId()));
        assertEquals("Lava Advanced Industry Facility", CHAINS.name(template.buildings().getLast().typeId()));
        assertEquals(List.of(new Route(List.of(0, 1), ELECTROLYTES, 40), new Route(List.of(0, 1), WATER, 40),
                new Route(List.of(1, 0), COOLANT, 5)), template.routes().subList(0, 3).stream()
                .sorted((one, other) -> Integer.compare(one.typeId(), other.typeId())).toList());
    }

    @Test
    void whatIsExtractedWaitsInAStorageOfItsOwn() {
        PlanetTemplateWork work = make("Water", PlanetType.ICE, site(CommandCenter.LEVEL_4, 4_000, 2_500, 3));
        PlanetTemplate template = work.template();

        assertEquals(Set.of(STORAGE, LAUNCHPAD, EXTRACTOR, BASIC_FACTORY), work.counts().keySet());
        assertEquals("Water - Level IV, " + template.heads() + " heads", template.comment());
        assertTrue(template.buildings().stream().allMatch(building -> building.heads() <= 10));
        assertEquals(Set.of(STORAGE), stores(work, AQUEOUS_LIQUIDS));
        assertEquals(Set.of(LAUNCHPAD), stores(work, WATER));
        assertEquals(Set.of(WATER), work.most().takenAway().keySet());
    }

    private static Set<PlanetBuilding> stores(PlanetTemplateWork work, int typeId) {
        return work.template().routes().stream().filter(route -> route.typeId() == typeId)
                .flatMap(route -> Stream.of(route.from(), route.to())).map(work::kind)
                .filter(kind -> kind.capacity() > 0).collect(Collectors.toSet());
    }

    @Test
    void theFileIsReadBackAsItWasMade() {
        PlanetTemplateWork work = make("Water", PlanetType.OCEANIC, site(CommandCenter.LEVEL_5, 6_540, 2_500, 3));

        Stored file = PlanetTemplateMaker.file(work, new Planet(1, 2, PlanetType.OCEANIC, 6_540));

        assertEquals(work.template(), PlanetTemplateFormat.read(file.json()).orElseThrow());
        assertEquals(work.template(), file.template());
        assertEquals(work.template().comment() + ".json", file.fileName());
        assertTrue(file.json().contains("\"Diam\":13080.0"), file::json);
        assertTrue(file.json().contains("\"Pln\":2014"), file::json);
        assertTrue(file.json().contains("\"S\":null"), file::json);
    }

    @Test
    void aCommandCenterThatIsTooSmallGetsTheLeastThereCanBe() {
        PlanetTemplateWork factory = make("Coolant", PlanetType.GAS, site(CommandCenter.LEVEL_0, 4_000, 0, 1));
        PlanetTemplateWork miner = make("Water", PlanetType.GAS, site(CommandCenter.LEVEL_0, 4_000, 2_500, 1));

        assertEquals(Map.of(ADVANCED_FACTORY, 1, LAUNCHPAD, 1), factory.counts());
        assertEquals(Map.of(EXTRACTOR, 1, STORAGE, 1, LAUNCHPAD, 1, BASIC_FACTORY, 1), miner.counts());
        assertEquals(-1, factory.headsThatFit(CommandCenter.LEVEL_0, 4_000));
        assertEquals(-1, miner.headsThatFit(CommandCenter.LEVEL_0, 4_000));
    }

    @Test
    void whatNoStorageHoldsLongEnoughStillGetsAFactoryForEachStore() {
        String product = CHAINS.items(PlanetTier.P4).getFirst().name();
        PlanetTemplateWork work = make(product, PlanetType.BARREN, site(CommandCenter.LEVEL_5, 5_000, 0, 14));

        int stores = work.counts().get(LAUNCHPAD) + work.counts().get(STORAGE);
        assertEquals(stores, work.counts().get(HIGH_TECH_FACTORY));
        assertTrue(stores > 5);
    }

    // as much as the Planner says, but for the storage the raw resources wait in
    @ParameterizedTest
    @ValueSource(ints = {1, 3, 7})
    void theyMakeAboutWhatThePlannerSays(int days) {
        for (PlanetItem product : maker.products()) {
            int typeId = product.typeId();
            boolean extracted = CHAINS.tier(typeId) == PlanetTier.P1;
            Site site = site(CommandCenter.LEVEL_5, 5_000, 2_500, days);
            ColonyWork work = CHAINS.work(typeId, item -> !extracted && item != typeId);
            double planned = ColonyDesign.most(site, List.of(), work, Double.MAX_VALUE);
            ColonyDesign design = new ColonyDesign(site, List.of(new Job(work, planned)));

            PlanetTemplateWork made = maker.make(typeId, maker.usualPlanet(typeId).type(), site);
            double perHour = flow(made, site).takenAway().get(typeId);
            assertTrue(perHour > planned * 0.75 && perHour < planned * 1.1, () -> product.name() + ": " + perHour
                    + " instead of " + planned + ", " + made.counts() + " and " + design.factories());
        }
    }

    @ParameterizedTest
    @EnumSource(value = CommandCenter.class, names = "LEVEL_0", mode = EnumSource.Mode.EXCLUDE)
    void everyOneFitsAndWorks(CommandCenter commandCenter) {
        for (PlanetItem product : maker.products()) {
            boolean extracted = CHAINS.tier(product.typeId()) == PlanetTier.P1;
            for (int radius : new int[]{350, 3_000, 10_000, 40_000, 159_270}) {
                for (int days : new int[]{1, 3, 6, 14}) {
                    for (double perHead : extracted ? new double[]{200, 1_500, 3_500, 30_000} : new double[]{0}) {
                        Site site = site(commandCenter, radius, perHead, days);
                        PlanetType type = maker.usualPlanet(product.typeId()).type();
                        check(maker.make(product.typeId(), type, site), site, product.name() + " on " + type + ", "
                                + site);
                    }
                }
            }
        }
    }

    private static Flow flow(PlanetTemplateWork work, Site site) {
        return work.flow(site.perHead(), work.template().heads(), work.heads().keySet());
    }

    private static void check(PlanetTemplateWork work, Site site, String what) {
        PlanetTemplate template = work.template();
        assertEquals(List.of(), work.problems(), what);
        assertEquals(template.heads(), work.headsThatFit(site.commandCenter(), site.radiusKm()), what);
        assertTrue(template.routes().stream().allMatch(route -> route.path().size() <= MOST_STOPS
                && new HashSet<>(route.path()).size() == route.path().size()), what);
        assertEquals(template.buildings().size(), linked(template).size(), what);
        assertEquals(template.buildings().size() - 1, template.links().size(), what);
        double hours = flow(work, site).hours();
        assertTrue(hours >= site.hoursBetweenVisits() || work.counts().containsKey(HIGH_TECH_FACTORY)
                && site.hoursBetweenVisits() > 200, () -> what + " waits after " + hours);
        assertTrue(mostOnALink(work, site.perHead()) < LINK_CAPACITY, what);
        List<Building> buildings = template.buildings();
        for (int i = 0; i < buildings.size(); i++) {
            for (int j = 0; j < i; j++) {
                assertTrue(template.angle(new Link(i, j, 0)) > LEAST_APART, what);
            }
        }
    }

    private static Set<Integer> linked(PlanetTemplate template) {
        Set<Integer> linked = new HashSet<>(Set.of(0));
        while (template.links().stream().anyMatch(link -> linked.contains(link.from()) != linked.contains(link.to()))) {
            template.links().stream().filter(link -> linked.contains(link.from()) || linked.contains(link.to()))
                    .forEach(link -> linked.addAll(List.of(link.from(), link.to())));
        }
        return linked;
    }

    private static double mostOnALink(PlanetTemplateWork work, double perHead) {
        PlanetTemplate template = work.template();
        return template.links().stream().mapToDouble(link -> template.routes().stream()
                .filter(route -> IntStream.range(1, route.path().size()).anyMatch(step ->
                        link.joins(route.path().get(step - 1), route.path().get(step))))
                .mapToDouble(route -> perHour(work, route, perHead) * CHAINS.item(route.typeId()).volume()).sum())
                .max().orElse(0);
    }

    private static double perHour(PlanetTemplateWork work, Route route, double perHead) {
        Building from = work.template().buildings().get(route.from());
        if (work.kind(route.from()) == EXTRACTOR) {
            return from.heads() * perHead;
        }
        Integer product = from.productId() == null ? work.template().buildings().get(route.to()).productId()
                : from.productId();
        return route.quantity() * 3_600.0 / CHAINS.recipe(product).cycleSeconds();
    }
}
