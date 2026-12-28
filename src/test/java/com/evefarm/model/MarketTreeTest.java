package com.evefarm.model;

import com.evefarm.model.MarketTree.Entry;
import com.evefarm.model.MarketTree.Group;
import com.evefarm.model.MarketTree.Item;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static com.evefarm.model.MarketTreeFixture.ASTERO_SKIN_ITEM;
import static com.evefarm.model.MarketTreeFixture.FRIGATES;
import static com.evefarm.model.MarketTreeFixture.FRIGATE_SKINS;
import static com.evefarm.model.MarketTreeFixture.MARAUDERS;
import static com.evefarm.model.MarketTreeFixture.MATERIALS;
import static com.evefarm.model.MarketTreeFixture.MINERALS;
import static com.evefarm.model.MarketTreeFixture.MINMATAR_FRIGATES;
import static com.evefarm.model.MarketTreeFixture.NOTHING_SOLD;
import static com.evefarm.model.MarketTreeFixture.PIRATE_SKINS;
import static com.evefarm.model.MarketTreeFixture.PYERITE_ITEM;
import static com.evefarm.model.MarketTreeFixture.RIFTER;
import static com.evefarm.model.MarketTreeFixture.RIFTER_ITEM;
import static com.evefarm.model.MarketTreeFixture.SHIPS;
import static com.evefarm.model.MarketTreeFixture.SHIP_SKINS;
import static com.evefarm.model.MarketTreeFixture.SLASHER;
import static com.evefarm.model.MarketTreeFixture.SLASHER_ITEM;
import static com.evefarm.model.MarketTreeFixture.TRITANIUM_ITEM;
import static com.evefarm.model.MarketTreeFixture.VARGUR;
import static com.evefarm.model.MarketTreeFixture.VARGUR_ITEM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketTreeTest {

    private final MarketTree tree = MarketTreeFixture.tree();

    @Test
    void theGroupsAndTheItemsAreSortedByNameAndAGroupWithNothingInItIsLeftOut() {
        assertEquals(List.of(MATERIALS, SHIPS), tree.topGroups());
        assertEquals(List.of(FRIGATES, MARAUDERS), tree.groupsIn(SHIPS));
        assertEquals(List.of(), tree.groupsIn(MINERALS));
        assertEquals(List.of(PYERITE_ITEM, TRITANIUM_ITEM), tree.itemsIn(MINERALS));
        assertTrue(tree.group(NOTHING_SOLD.id()).isEmpty());
        assertEquals(6, tree.groups().size());
        assertEquals(5, tree.items().size());
    }

    @Test
    void aGroupHoldsEverythingInItsOwnGroupsToo() {
        assertEquals(List.of(RIFTER_ITEM, SLASHER_ITEM, VARGUR_ITEM), tree.everythingIn(SHIPS));
        assertEquals(List.of(), tree.itemsIn(SHIPS));
        assertEquals(3, tree.size(SHIPS));
        assertEquals(1, tree.size(MARAUDERS));
    }

    @Test
    void theOldestItemInAGroupStandsForIt() {
        assertEquals(SLASHER, tree.pictureOf(SHIPS));
        assertEquals(VARGUR, tree.pictureOf(MARAUDERS));
        assertEquals(RIFTER, tree.pictureOf(RIFTER_ITEM));
    }

    @Test
    void theSkinsAreKnownByTheirGroupWhateverTheirNameIs() {
        MarketTree withSkins = MarketTreeFixture.treeWithSkins();
        for (Entry skin : List.of(SHIP_SKINS, FRIGATE_SKINS, PIRATE_SKINS, ASTERO_SKIN_ITEM)) {
            assertTrue(withSkins.isSkin(skin), skin.name());
        }
        for (Entry other : List.of(SHIPS, FRIGATES, RIFTER_ITEM, new Group(1955, null, "Made After the SKINs"),
                new Item(1, 12345, "Stray SKIN", 1))) {
            assertFalse(withSkins.isSkin(other), other.name());
        }
    }

    @Test
    void theGroupsAboveBeginAtTheTop() {
        assertEquals(List.of(SHIPS, FRIGATES, MINMATAR_FRIGATES), tree.above(RIFTER_ITEM));
        assertEquals(List.of(SHIPS, FRIGATES), tree.above(MINMATAR_FRIGATES));
        assertEquals(List.of(), tree.above(SHIPS));
        assertEquals(List.of(), tree.above(new Item(1, 12345, "Stray", 1)));
    }

    @Test
    void aGroupOfAMissingGroupIsAtTheTopAndACircleOfGroupsIsLeftOut() {
        Group lost = new Group(1, 12345, "Lost");
        Group chicken = new Group(2, 3, "Chicken");
        Group egg = new Group(3, 2, "Egg");
        Item compass = new Item(10, 1, "Compass", 1);
        MarketTree odd = new MarketTree(List.of(lost, chicken, egg),
                List.of(compass, new Item(11, 3, "Yolk", 1), new Item(12, 777, "Stray", 1)));

        assertEquals(List.of(lost), odd.topGroups());
        assertEquals(List.of(lost), odd.above(compass));
        assertEquals(List.of(), odd.above(lost));
        assertEquals(List.of(compass), List.copyOf(odd.items()));
        assertTrue(odd.item(12).isEmpty());
    }

    @Test
    void anItemIsFoundByAnyOfItsWordsTheClosestNameFirst() {
        MarketTree ammunition = new MarketTree(List.of(new Group(1, null, "Ammunition")), List.of(
                new Item(1, 1, "Caldari Navy Scourge Heavy Missile", 1),
                new Item(2, 1, "Scourge Rage Heavy Missile", 1), new Item(3, 1, "Scourge Rocket", 1),
                new Item(4, 1, "Navy Cap Booster 100", 1), new Item(5, 1, "Old Navy Tag", 1)));

        assertEquals(List.of("Scourge Rocket", "Scourge Rage Heavy Missile", "Caldari Navy Scourge Heavy Missile"),
                names(ammunition.findItems("scourge", 10)));
        assertEquals(List.of("Caldari Navy Scourge Heavy Missile"), names(ammunition.findItems("  heavy NAVY ", 10)));
        assertEquals(List.of("Navy Cap Booster 100", "Old Navy Tag", "Caldari Navy Scourge Heavy Missile"),
                names(ammunition.findItems("navy", 10)));
        assertEquals(List.of("Scourge Rocket"), names(ammunition.findItems("scourge", 1)));
        assertEquals(List.of(), ammunition.findItems(" ", 10));
        assertEquals(List.of(), ammunition.findItems("tritanium", 10));
    }

    @Test
    void theGroupsAreFoundTheSameWay() {
        assertEquals("Marauders, Materials", tree.findGroups("ma", 2).stream().map(Group::name)
                .collect(Collectors.joining(", ")));
        assertEquals(List.of(MINERALS), tree.findGroups("mineral", 5));
        assertFalse(tree.isEmpty());
        assertTrue(new MarketTree(List.of(SHIPS), List.of()).isEmpty());
    }

    private static List<String> names(List<Item> items) {
        return items.stream().map(Item::name).toList();
    }
}
