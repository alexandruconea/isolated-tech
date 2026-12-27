package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.RefiningSetup;
import com.evefarm.model.SellingFees;
import com.evefarm.service.GasReactionService;
import com.evefarm.service.GasReactionService.Reactions;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.OreValues;
import com.evefarm.service.Refining;

import java.time.Duration;
import java.util.Collection;
import java.util.function.Consumer;

final class OreMarket implements PriceLoader.Source<OreMarket.Loaded> {

    private final AppContext appContext;
    private final boolean ofGasReactions;
    private final PriceLoader<Loaded> loader;

    record Loaded(OreCatalog catalog, Reactions reactions, Prices prices, SellingFees fees, Refining refining) {

        static final Loaded NOTHING = new Loaded(OreCatalog.EMPTY, Reactions.NONE, Prices.NONE,
                new SellingFees(null, 0, 0),
                new Refining(RefiningSetup.fixed(RefiningSetup.BEST_YIELD, RefiningSetup.BEST_GAS_YIELD), skill -> 5));

        Loaded with(Refining newRefining) {
            return new Loaded(catalog, reactions, prices, fees, newRefining);
        }

        boolean isEmpty() {
            return catalog.ores().isEmpty();
        }
    }

    private OreMarket(AppContext appContext, boolean ofGasReactions, Consumer<Loaded> show, Consumer<String> say) {
        this.appContext = appContext;
        this.ofGasReactions = ofGasReactions;
        this.loader = new PriceLoader<>(appContext.marketPriceService, this, ofGasReactions ? "reactions" : "ores",
                show, say);
    }

    static OreMarket ofOres(AppContext appContext, Consumer<Loaded> show, Consumer<String> say) {
        return new OreMarket(appContext, false, show, say);
    }

    static OreMarket ofGasReactions(AppContext appContext, Consumer<Loaded> show, Consumer<String> say) {
        return new OreMarket(appContext, true, show, say);
    }

    void load(MarketPlace place, boolean again) {
        loader.load(place, again);
    }

    @Override
    public Loaded nothing() {
        return Loaded.NOTHING.with(appContext.refiningService.refining());
    }

    @Override
    public Loaded read(MarketPlace place, Duration maxAge) {
        appContext.oreCatalogService.refreshIfStale();
        OreCatalog catalog = appContext.oreCatalogService.catalog();
        Reactions reactions = ofGasReactions ? appContext.gasReactionService.read(catalog) : Reactions.NONE;
        Collection<Integer> pricedTypes = ofGasReactions ? GasReactionService.pricedTypes(reactions, catalog)
                : OreValues.pricedTypes(catalog.ores().values().stream().filter(OreValues::isWorthShowing).toList());
        return new Loaded(catalog, reactions, appContext.marketPriceService.prices(place, pricedTypes, maxAge),
                appContext.sellingFeesService.feesAt(place), appContext.refiningService.refining());
    }

    @Override
    public Prices prices(Loaded loaded) {
        return loaded.prices();
    }

    @Override
    public Loaded with(Loaded loaded, Prices prices) {
        return new Loaded(loaded.catalog(), loaded.reactions(), prices, loaded.fees(),
                appContext.refiningService.refining());
    }
}
