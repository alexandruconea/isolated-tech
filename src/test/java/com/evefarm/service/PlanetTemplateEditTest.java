package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Place;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ColonyDesign.Site;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.model.PlanetBuilding.ADVANCED_FACTORY;
import static com.evefarm.model.PlanetBuilding.BASIC_FACTORY;
import static com.evefarm.model.PlanetBuilding.EXTRACTOR;
import static com.evefarm.model.PlanetBuilding.HIGH_TECH_FACTORY;
import static com.evefarm.model.PlanetBuilding.LAUNCHPAD;
import static com.evefarm.model.PlanetBuilding.STORAGE;
import static com.evefarm.service.PlanetTemplateFixtures.CATALOG;
import static com.evefarm.service.PlanetTemplateFixtures.CHAINS;
import static com.evefarm.service.PlanetTemplateFixtures.template;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetTemplateEditTest {

    private static final double AS_NEAR_AS_EVE_ALLOWS = 0.012;
    private static final int RAW_WATER = id("Aqueous Liquids");
    private static final int WATER = id("Water");
    private static final int ELECTROLYTES = id("Electrolytes");
    private static final int COOLANT = id("Coolant");

    private final PlanetTemplateEdit edit = new PlanetTemplateEdit(CHAINS);

    private static int id(String name) {
        return PlanetFixtures.typeId(CATALOG, name);
    }

    private PlanetTemplate start() {
        return edit.empty("Mine", 5, PlanetType.BARREN);
    }

    private PlanetTemplate add(PlanetTemplate to, PlanetBuilding kind) {
        return edit.add(to, kind, PlanetType.BARREN, null);
    }

    private PlanetTemplate makingWater() {
        PlanetTemplate extractor = add(add(start(), STORAGE), EXTRACTOR);
        return add(edit.make(extractor, Set.of(2), RAW_WATER), BASIC_FACTORY);
    }

    private static List<String> routes(PlanetTemplate template) {
        return template.routes().stream().map(route -> route.from() + " " + CHAINS.name(route.typeId()) + " "
                + route.quantity() + " " + route.to()).sorted().toList();
    }

    private void isSound(PlanetTemplate template, String how) {
        List<Building> buildings = template.buildings();
        for (int i = 0; i < buildings.size(); i++) {
            for (int j = 0; j < i; j++) {
                assertTrue(buildings.get(i).place().angle(buildings.get(j).place()) >= AS_NEAR_AS_EVE_ALLOWS - 1e-6,
                        how);
            }
        }
        assertEquals(List.of(), edit.work(template).problems(), how);
        assertEquals(Set.of(), edit.work(template).notWorking(), how);
        assertTrue(template.links().size() >= buildings.size() - 1, how);
        assertTrue(template.routes().stream().allMatch(route -> new HashSet<>(route.path()).size()
                == route.path().size() && route.path().size() <= PlanetTemplateWork.MOST_BETWEEN + 2), how);
    }

    @Test
    void aNewOneHasALaunchpad() {
        PlanetTemplate empty = start();

        assertEquals("Mine", empty.comment());
        assertEquals(5, empty.commandCenterLevel());
        assertEquals(LAUNCHPAD, edit.work(empty).kind(0));
        assertEquals(PlanetType.BARREN, edit.planetOf(empty));
        assertEquals("Yours", edit.named(empty, "Yours", 3).comment());
        assertEquals(3, edit.named(empty, "Yours", 3).commandCenterLevel());
    }

    @Test
    void theLinksAndRoutesOfWhatIsAddedAreMade() {
        PlanetTemplate water = makingWater();

        assertEquals(WATER, water.buildings().get(3).productId(), "it makes what can be made from the raw one");
        assertEquals(List.of("1 Aqueous Liquids 3000 3", "2 Aqueous Liquids 30000 1", "3 Water 20 0"),
                routes(water));
        isSound(water, "water");

        PlanetTemplate both = add(water, ADVANCED_FACTORY);
        PlanetTemplate coolant = edit.make(both, Set.of(4), COOLANT);
        assertEquals(List.of("0 Electrolytes 40 4", "0 Water 40 4", "4 Coolant 5 0"),
                routes(coolant).stream().filter(route -> route.contains("4")).toList());
        assertEquals(Set.of(ELECTROLYTES), edit.work(coolant).most().brought().keySet());
        isSound(coolant, "coolant");
    }

    @Test
    void theNextOneMakesWhatIsMissing() {
        PlanetTemplate coolant = edit.make(add(start(), ADVANCED_FACTORY), Set.of(1), COOLANT);

        PlanetTemplate first = add(coolant, BASIC_FACTORY);
        PlanetTemplate second = add(first, BASIC_FACTORY);
        assertEquals(Set.of(WATER, ELECTROLYTES), Set.of(first.buildings().getLast().productId(),
                second.buildings().getLast().productId()));
        assertEquals(COOLANT, add(second, ADVANCED_FACTORY).buildings().getLast().productId(),
                "then the same as the others");
        assertNull(add(start(), BASIC_FACTORY).buildings().getLast().productId());
    }

    @Test
    void aBuildingLandsBesideTheOthersOrWhereItIsWanted() {
        PlanetTemplate empty = start();
        Place launchpad = empty.buildings().getFirst().place();

        PlanetTemplate over = edit.add(empty, STORAGE, PlanetType.BARREN, launchpad);
        assertEquals(PlanetTemplateLayout.GAP, over.buildings().get(1).place().angle(launchpad), 2e-5);

        Place far = new Place(launchpad.latitude() + 0.05, launchpad.longitude());
        PlanetTemplate away = edit.add(empty, STORAGE, PlanetType.BARREN, far);
        assertEquals(0, away.buildings().get(1).place().angle(far), 2e-5);
        assertEquals(away.buildings().get(1).place(), edit.landing(empty, null, far));

        PlanetTemplate back = edit.move(away, 1, new Place(launchpad.latitude() + 0.013, launchpad.longitude()));
        assertEquals(PlanetTemplateLayout.GAP, back.buildings().get(1).place().angle(launchpad), 2e-5);
        assertTrue(edit.landing(empty, null, new Place(1.5, -0.2)).longitude() > 0);
    }

    @Test
    void whatIsMovedGoesToTheNearestStoreAndAStoreKeepsItsOwn() {
        PlanetTemplate one = edit.make(add(start(), BASIC_FACTORY), Set.of(1), WATER);
        Place far = new Place(one.buildings().getFirst().latitude(), one.buildings().getFirst().longitude() + 0.08);
        PlanetTemplate two = edit.add(one, LAUNCHPAD, PlanetType.BARREN, far);
        assertEquals(List.of("0 Aqueous Liquids 3000 1", "1 Water 20 0"), routes(two));

        PlanetTemplate factoryMoved = edit.move(two, 1, far);
        assertEquals(List.of("1 Water 20 2", "2 Aqueous Liquids 3000 1"), routes(factoryMoved));
        isSound(factoryMoved, "the factory");

        PlanetTemplate storeMoved = edit.move(two, 0, new Place(far.latitude(), far.longitude() + 0.03));
        assertEquals(routes(two), routes(storeMoved));
        isSound(storeMoved, "the store");
    }

    @Test
    void anotherStoreCanBeChosen() {
        PlanetTemplate two = add(edit.make(add(start(), BASIC_FACTORY), Set.of(1), WATER), LAUNCHPAD);
        assertEquals(List.of(0, 2), edit.storesFor(two, RAW_WATER, true).stream().sorted().toList());

        PlanetTemplate sent = edit.use(two, Set.of(1), WATER, false, 2);
        assertEquals(List.of("0 Aqueous Liquids 3000 1", "1 Water 20 2"), routes(sent));
        PlanetTemplate taken = edit.use(sent, Set.of(1), RAW_WATER, true, 2);
        assertEquals(List.of("1 Water 20 2", "2 Aqueous Liquids 3000 1"), routes(taken));
        isSound(taken, "taken");
    }

    @Test
    void whatIsRemovedTakesItsRoutesAlong() {
        PlanetTemplate water = makingWater();

        PlanetTemplate without = edit.remove(water, Set.of(1));
        assertEquals(3, without.buildings().size());
        assertEquals(List.of("0 Aqueous Liquids 3000 2", "1 Aqueous Liquids 30000 0", "2 Water 20 0"),
                routes(without), "the launchpad does the work of the storage");
        isSound(without, "without the storage");

        PlanetTemplate alone = edit.remove(water, Set.of(1, 2, 3));
        assertEquals(1, alone.buildings().size());
        assertEquals(List.of(), alone.links());
        assertEquals(List.of(), alone.routes());
        assertEquals(List.of(), edit.remove(alone, Set.of(0)).buildings());
        PlanetTemplate again = edit.add(edit.remove(alone, Set.of(0)), LAUNCHPAD, PlanetType.BARREN, null);
        assertEquals(start().buildings(), again.buildings());
    }

    @Test
    void anotherProductGetsItsOwnRoutes() {
        PlanetTemplate water = makingWater();

        PlanetTemplate metals = edit.make(water, Set.of(3), id("Reactive Metals"));
        assertEquals(List.of("1 Base Metals 3000 3", "2 Aqueous Liquids 30000 1", "3 Reactive Metals 20 0"),
                routes(metals));
        assertEquals(4, edit.heads(water, Set.of(2), 4).buildings().get(2).heads());
        assertEquals("2 Aqueous Liquids 12000 1", routes(edit.heads(water, Set.of(2), 4)).get(1));
        PlanetTemplate nothing = edit.make(water, Set.of(3), null);
        assertEquals(Set.of(3), edit.work(nothing).notWorking());
    }

    @Test
    void aNewExtractorGetsTheHeadsThereIsRoomFor() {
        PlanetTemplate two = add(add(start(), EXTRACTOR), EXTRACTOR);
        assertEquals(2 * PlanetTemplateEdit.MOST_HEADS, two.heads());

        assertEquals(two, edit.withRoom(two, 2, CommandCenter.LEVEL_5, 5_000));
        PlanetTemplate fewer = edit.withRoom(two, 2, CommandCenter.LEVEL_3, 5_000);
        assertEquals(edit.work(two).headsThatFit(CommandCenter.LEVEL_3, 5_000), fewer.heads(), "as many as fit");
        assertEquals(PlanetTemplateEdit.MOST_HEADS, fewer.buildings().get(1).heads());
        assertEquals(fewer.heads() - PlanetTemplateEdit.MOST_HEADS, fewer.buildings().get(2).heads());
        assertSame(two, edit.withRoom(two, 2, CommandCenter.LEVEL_0, 5_000), "nothing fits");
        PlanetTemplate four = edit.heads(two, Set.of(1), 4);
        assertEquals(4, add(four, EXTRACTOR).buildings().getLast().heads(), "as many as the first one");
    }

    @Test
    void onAnotherPlanetTheSameBuildingsStand() {
        PlanetTemplate gas = edit.on(makingWater(), PlanetType.GAS);

        assertEquals(PlanetType.GAS, edit.planetOf(gas));
        assertEquals(edit.work(makingWater()).counts(), edit.work(gas).counts());
        assertEquals(makingWater(), edit.on(gas, PlanetType.BARREN));
        assertFalse(edit.canBuild(HIGH_TECH_FACTORY, PlanetType.GAS));
        assertTrue(edit.canBuild(HIGH_TECH_FACTORY, PlanetType.TEMPERATE));

        PlanetTemplate highTech = add(start(), HIGH_TECH_FACTORY);
        assertEquals(highTech.buildings().get(1), edit.on(highTech, PlanetType.GAS).buildings().get(1));
    }

    @Test
    void onlyWhatIsFoundOrMadeThereIsOffered() {
        assertEquals(PlanetType.BARREN.resources().stream().map(CHAINS::name).sorted().toList(),
                edit.products(EXTRACTOR, PlanetType.BARREN).stream().map(PlanetItem::name).sorted().toList());
        assertTrue(edit.products(ADVANCED_FACTORY, PlanetType.GAS).stream()
                .anyMatch(item -> item.typeId() == COOLANT));
        assertEquals(List.of(), edit.products(STORAGE, PlanetType.BARREN));
    }

    @Test
    void aTemplateOfThePlayerIsRepairedOnlyWhereItIsChanged() {
        PlanetTemplate coolant = template(PlanetTemplateFixtures.COOLANT);

        PlanetTemplate more = edit.add(coolant, ADVANCED_FACTORY, PlanetType.BARREN, null);
        assertEquals(COOLANT, more.buildings().getLast().productId());
        assertEquals(coolant.buildings(), more.buildings().subList(0, 3));
        assertTrue(more.links().containsAll(coolant.links()));
        assertTrue(more.routes().containsAll(coolant.routes()));
        assertEquals(coolant.routes().size() + 3, more.routes().size());
    }

    @Test
    void whatIsNotKnownIsLeftAlone() {
        PlanetTemplate strange = template(PlanetTemplateFixtures.COOLANT
                .replace("\"T\": 2544}",
                        "\"T\": 2544}, {\"H\": 0, \"La\": 1.52, \"Lo\": 0.012, \"S\": null, \"T\": 34}")
                .replace("\"L\": [", "\"L\": [{\"S\": 3, \"D\": 4, \"Lv\": 0}, "));
        assertEquals(34, strange.buildings().get(3).typeId());

        PlanetTemplate changed = edit.heads(edit.make(add(edit.move(strange, 3, new Place(1.6, 0.1)), EXTRACTOR),
                Set.of(3), COOLANT), Set.of(4), 3);
        assertEquals(34, changed.buildings().get(3).typeId());
        assertEquals(5, changed.buildings().size());
        assertEquals(strange.routes(), changed.routes());
        assertEquals(4, edit.remove(changed, Set.of(3)).buildings().size());
        assertEquals(34, edit.on(changed, PlanetType.GAS).buildings().get(3).typeId());
    }

    // whatever is done in whatever order, the template stays one that EVE accepts
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void itStaysSoundWhateverIsDone(int seed) {
        Random random = new Random(seed);
        PlanetTemplateMaker maker = new PlanetTemplateMaker(CHAINS);
        for (PlanetItem product : maker.products()) {
            PlanetType type = maker.usualPlanet(product.typeId()).type();
            PlanetTemplate now = maker.make(product.typeId(), type,
                    new Site(CommandCenter.LEVEL_5, 5_000, 2_500, 72)).template();
            StringBuilder done = new StringBuilder(product.name());
            for (int step = 0; step < 8; step++) {
                now = change(now, type, random, done);
                isSound(now, done.toString());
                PlanetTemplate reached = now;
                Set<Integer> made = now.buildings().stream().map(Building::productId).filter(Objects::nonNull)
                        .collect(Collectors.toSet());
                assertTrue(now.routes().stream().filter(route -> made.contains(route.typeId())
                        && edit.work(reached).kind(route.from()).capacity() > 0).allMatch(route ->
                        reached.routes().stream().anyMatch(other -> other.typeId() == route.typeId()
                                && other.to() == route.from())), () -> "taken where it never arrives: " + done);
            }
        }
    }

    private PlanetTemplate change(PlanetTemplate template, PlanetType type, Random random, StringBuilder done) {
        PlanetTemplateWork work = edit.work(template);
        int one = random.nextInt(template.buildings().size());
        Place near = template.buildings().get(one).place();
        Place wanted = new Place(near.latitude() + random.nextGaussian() * 0.03,
                near.longitude() + random.nextGaussian() * 0.03);
        switch (random.nextInt(5)) {
            case 0 -> {
                done.append(", move ").append(one);
                return edit.move(template, one, wanted);
            }
            case 1 -> {
                PlanetBuilding kind = List.of(EXTRACTOR, BASIC_FACTORY, ADVANCED_FACTORY, STORAGE, LAUNCHPAD)
                        .get(random.nextInt(5));
                done.append(", add ").append(kind);
                PlanetTemplate added = edit.add(template, kind, type, random.nextBoolean() ? wanted : null);
                int last = added.buildings().size() - 1;
                return kind.capacity() > 0 || added.buildings().get(last).productId() != null ? added
                        : edit.make(added, Set.of(last), any(edit.products(kind, type), random).typeId());
            }
            case 2 -> {
                boolean isLastStore = work.kind(one).capacity() > 0 && IntStream.range(0, template.buildings().size())
                        .filter(i -> work.kind(i).capacity() > 0).count() == 1;
                done.append(", remove ").append(one);
                return isLastStore ? template : edit.remove(template, Set.of(one));
            }
            case 3 -> {
                List<PlanetItem> products = edit.products(work.kind(one), type);
                done.append(", make ").append(one);
                return products.isEmpty() ? template
                        : edit.make(template, Set.of(one), any(products, random).typeId());
            }
            default -> {
                done.append(", use");
                if (template.routes().isEmpty()) {
                    return template;
                }
                Route route = any(template.routes(), random);
                boolean takes = work.kind(route.from()).capacity() > 0;
                List<Integer> stores = edit.storesFor(template, route.typeId(), takes);
                return stores.isEmpty() ? template : edit.use(template, Set.of(takes ? route.to() : route.from()),
                        route.typeId(), takes, any(stores, random));
            }
        }
    }

    private static <T> T any(List<T> all, Random random) {
        return all.get(random.nextInt(all.size()));
    }
}
