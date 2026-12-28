package com.evefarm.model;

import java.util.List;

public final class MarketTreeFixture {

    public static final int TRITANIUM = 34;
    public static final int PYERITE = 35;
    public static final int RIFTER = 587;
    public static final int SLASHER = 585;
    public static final int VARGUR = 28665;
    public static final int ASTERO_SKIN = 44219;

    public static final MarketTree.Group SHIPS = new MarketTree.Group(4, null, "Ships");
    public static final MarketTree.Group FRIGATES = new MarketTree.Group(1361, 4, "Frigates");
    public static final MarketTree.Group MINMATAR_FRIGATES = new MarketTree.Group(64, 1361, "Minmatar");
    public static final MarketTree.Group MARAUDERS = new MarketTree.Group(1080, 4, "Marauders");
    public static final MarketTree.Group MATERIALS = new MarketTree.Group(533, null, "Materials");
    public static final MarketTree.Group MINERALS = new MarketTree.Group(1857, 533, "Minerals");
    public static final MarketTree.Group NOTHING_SOLD = new MarketTree.Group(99, null, "Nothing Sold");
    public static final MarketTree.Group SHIP_SKINS = new MarketTree.Group(1954, null, "Ship SKINs");
    public static final MarketTree.Group FRIGATE_SKINS = new MarketTree.Group(1998, 1954, "Small Ships");
    public static final MarketTree.Group PIRATE_SKINS = new MarketTree.Group(2031, 1998, "Pirate Faction");

    public static final MarketTree.Item RIFTER_ITEM = new MarketTree.Item(RIFTER, 64, "Rifter", 2_500);
    public static final MarketTree.Item SLASHER_ITEM = new MarketTree.Item(SLASHER, 64, "Slasher", 2_500);
    public static final MarketTree.Item VARGUR_ITEM = new MarketTree.Item(VARGUR, 1080, "Vargur", 50_000);
    public static final MarketTree.Item TRITANIUM_ITEM = new MarketTree.Item(TRITANIUM, 1857, "Tritanium", 0.01);
    public static final MarketTree.Item PYERITE_ITEM = new MarketTree.Item(PYERITE, 1857, "Pyerite", 0.01);
    public static final MarketTree.Item ASTERO_SKIN_ITEM =
            new MarketTree.Item(ASTERO_SKIN, 2031, "Astero SOE Fire Cell", 0.01);

    public static MarketTree tree() {
        return new MarketTree(
                List.of(SHIPS, MINERALS, MINMATAR_FRIGATES, MARAUDERS, FRIGATES, NOTHING_SOLD, MATERIALS),
                List.of(TRITANIUM_ITEM, SLASHER_ITEM, VARGUR_ITEM, RIFTER_ITEM, PYERITE_ITEM));
    }

    public static MarketTree treeWithSkins() {
        return new MarketTree(
                List.of(SHIPS, FRIGATES, MINMATAR_FRIGATES, SHIP_SKINS, FRIGATE_SKINS, PIRATE_SKINS),
                List.of(RIFTER_ITEM, ASTERO_SKIN_ITEM));
    }

    private MarketTreeFixture() {
    }
}
