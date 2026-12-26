package com.evefarm.ui;

import com.evefarm.model.PlanetSchematic;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetScheme;
import com.evefarm.service.PlanetScheme.Item;
import com.evefarm.service.PlanetScheme.Kind;
import com.evefarm.service.PlanetScheme.Node;
import com.evefarm.service.PlanetsThere;
import com.evefarm.util.Text;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

record PlanetNodeText(String title, String kind, String first, String second, boolean warning, boolean product) {

    private static final int SECONDS_PER_MINUTE = 60;
    private static final int SECONDS_PER_HOUR = 3_600;

    record Around(String place, PlanetsThere there) {
    }

    static PlanetNodeText of(Node node, PlanetScheme scheme, PlanetChains chains, Around around) {
        return switch (node) {
            case null -> nothing(scheme, chains, around);
            case Kind kind -> ofPlanet(kind, scheme, chains, around);
            case Item(int typeId) when chains.recipe(typeId) == null -> ofRaw(typeId, chains, around);
            case Item(int typeId) -> ofProduct(typeId, chains, around);
        };
    }

    private static PlanetNodeText nothing(PlanetScheme scheme, PlanetChains chains, Around around) {
        return new PlanetNodeText("Point at anything to see what it is made from and what it goes into", "",
                "Click it to keep it, or double-click a product to plan it.", around == null ? ""
                : summary(scheme, chains, around), false, false);
    }

    static String summary(PlanetScheme scheme, PlanetChains chains, Around around) {
        List<Integer> items = scheme.columns().stream().flatMap(List::stream).filter(Item.class::isInstance)
                .map(node -> ((Item) node).typeId()).toList();
        List<Integer> raws = items.stream().filter(typeId -> chains.recipe(typeId) == null).toList();
        long found = raws.stream().filter(around.there()::has).count();
        long made = items.stream().filter(typeId -> chains.recipe(typeId) != null
                && around.there().canMake(chains, typeId)).count();
        int products = items.size() - raws.size();
        return around.place() + " has " + (found == raws.size() ? "all " + found : found + " of the " + raws.size())
                + " raw resources, enough for " + (made == products ? "all " + made : made + " of the " + products)
                + " products.";
    }

    private static PlanetNodeText ofPlanet(Kind kind, PlanetScheme scheme, PlanetChains chains, Around around) {
        PlanetType type = kind.type();
        List<String> here = around == null ? List.of() : around.there().of(type);
        List<Integer> alone = scheme.goesInto(kind).stream().map(node -> ((Item) node).typeId())
                .filter(typeId -> chains.tier(typeId).compareTo(PlanetTier.P1) > 0).toList();
        return new PlanetNodeText(type.toString(), around == null ? "Planet" : here.isEmpty()
                ? "None in " + around.place() : here.size() + " in " + around.place() + ": " + String.join(", ", here),
                "Its raw resources are " + names(chains, type.resources()) + ".",
                alone.isEmpty() ? "" : "Enough by itself for " + names(chains, alone) + ".", false, false);
    }

    private static PlanetNodeText ofRaw(int typeId, PlanetChains chains, Around around) {
        int product = chains.usedIn(typeId).getFirst();
        String planets = "Extracted on " + Text.listed(PlanetType.with(typeId).stream().map(PlanetType::toString)
                .toList()) + " planets.";
        boolean missing = around != null && !around.there().has(typeId);
        return new PlanetNodeText(chains.name(typeId), kind(chains.tier(typeId)), work(product, chains),
                missing ? around.place() + " has none of it. " + planets : planets, missing, false);
    }

    private static PlanetNodeText ofProduct(int typeId, PlanetChains chains, Around around) {
        PlanetTier tier = chains.tier(typeId);
        Set<Integer> missing = around == null ? Set.of() : around.there().missing(chains, typeId);
        boolean impossible = around != null && !around.there().canMake(chains, typeId);
        String second = !missing.isEmpty() ? around.place() + " has no " + names(chains, missing) + "."
                : impossible ? around.place() + " has no Barren or Temperate planet, the only ones where it is made."
                : "It all starts from " + names(chains, chains.raws(typeId)) + ".";
        return new PlanetNodeText(chains.name(typeId), kind(tier), work(typeId, chains), second, impossible, true);
    }

    private static String kind(PlanetTier tier) {
        return tier + "  ·  " + tier.description();
    }

    static String work(int product, PlanetChains chains) {
        PlanetSchematic recipe = chains.recipe(product);
        String inputs = Text.listed(recipe.inputs().keySet().stream().sorted(Comparator.comparing(chains::name))
                .map(input -> Text.count(recipe.inputs().get(input)) + " " + chains.name(input)).toList());
        return chains.tier(product).madeIn().counted(1) + " turns " + inputs + " into "
                + Text.count(recipe.outputQuantity()) + " " + chains.name(product) + " "
                + every(recipe.cycleSeconds()) + ".";
    }

    private static String every(int seconds) {
        return seconds == SECONDS_PER_HOUR ? "every hour" : "every " + seconds / SECONDS_PER_MINUTE + " minutes";
    }

    private static String names(PlanetChains chains, Collection<Integer> typeIds) {
        return Text.listed(typeIds.stream().map(chains::name).sorted().toList());
    }
}
