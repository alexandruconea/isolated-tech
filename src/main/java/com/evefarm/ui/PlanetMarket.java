package com.evefarm.ui;

import com.evefarm.service.SellingFeesService;
import com.evefarm.service.PlanetPlanService;
import com.evefarm.service.MarketPriceService;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.SellingFees;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetPlanService.Situation;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

final class PlanetMarket implements PriceLoader.Source<PlanetMarket.Loaded> {

    private final MarketPriceService marketPriceService;
    private final PlanetPlanService planetPlanService;
    private final SellingFeesService sellingFeesService;
    private final PriceLoader<Loaded> loader;

    record Loaded(Situation situation, Prices prices, SellingFees fees) {

        static final Loaded NOTHING = new Loaded(Situation.NOTHING, Prices.NONE, new SellingFees(null, 0, 0));

        PlanetChains chains() {
            return situation.chains();
        }

        boolean isEmpty() {
            return chains().isEmpty();
        }

        Selling selling(PriceTerms.Terms terms) {
            return new Selling(prices, terms.price(), terms.fees(fees));
        }
    }

    PlanetMarket(MarketPriceService marketPriceService, PlanetPlanService planetPlanService,
                 SellingFeesService sellingFeesService, Consumer<Loaded> show, Consumer<String> say) {
        this.marketPriceService = marketPriceService;
        this.planetPlanService = planetPlanService;
        this.sellingFeesService = sellingFeesService;
        this.loader = new PriceLoader<>(marketPriceService, this, "planetary products", show, say);
    }

    void load(MarketPlace place, boolean again) {
        loader.load(place, again);
    }

    @Override
    public Loaded nothing() {
        return Loaded.NOTHING;
    }

    @Override
    public Loaded read(MarketPlace place, Duration maxAge) {
        Situation situation = planetPlanService.situation();
        List<Integer> typeIds = Arrays.stream(PlanetTier.values())
                .flatMap(tier -> situation.chains().items(tier).stream()).map(PlanetItem::typeId).toList();
        return new Loaded(situation, marketPriceService.prices(place, typeIds, maxAge),
                sellingFeesService.feesAt(place));
    }

    @Override
    public Prices prices(Loaded loaded) {
        return loaded.prices();
    }

    @Override
    public Loaded with(Loaded loaded, Prices prices) {
        return new Loaded(loaded.situation(), prices, loaded.fees());
    }
}
