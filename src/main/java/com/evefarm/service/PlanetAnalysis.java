package com.evefarm.service;

import com.evefarm.model.MarketPrice;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.PlanetAdvisor.Advice;
import com.evefarm.service.PlanetPlaces.Nearest;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.PlanetPlanner.Area;
import com.evefarm.service.PlanetPlanner.Market;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class PlanetAnalysis {

    public record Selling(Prices prices, MarketPrice price, double fees) {

        Market market(PlanetChains chains) {
            Map<Integer, Double> known = new HashMap<>();
            Arrays.stream(PlanetTier.values()).flatMap(tier -> chains.items(tier).stream()).forEach(item -> {
                Double paid = prices.price(item.typeId(), price);
                if (paid != null) {
                    known.put(item.typeId(), paid);
                }
            });
            return new Market(known, fees);
        }

        private String doubt(PlanetPlan plan) {
            return prices.doubt(plan.typeId(), price,
                    plan.perDay() * (price.isBuy() ? 1 : MarketPriceService.VOLUME_DAYS));
        }
    }

    public record Chosen(PlanetOption option, List<Advice> advice, List<Nearest> nearest) {
    }

    private final PlanetPlanService service;
    private final Situation situation;
    private final PlanetPlanSetup setup;
    private final Area area;
    private final Selling selling;
    private final Market market;
    private final PlanetPlanner planner;

    PlanetAnalysis(PlanetPlanService service, Situation situation, PlanetPlanSetup setup, Area area,
                   Selling selling) {
        this.service = service;
        this.situation = situation;
        this.setup = setup;
        this.area = area;
        this.selling = selling;
        this.market = selling.market(situation.chains());
        this.planner = service.planner(situation, area, setup, market);
    }

    public Area area() {
        return area;
    }

    public List<PlanetOption> options() {
        return Arrays.stream(PlanetTier.values()).filter(tier -> tier != PlanetTier.RAW)
                .map(situation.chains()::items).flatMap(Collection::stream).toList().parallelStream()
                .map(item -> option(planner.most(item.typeId()))).toList();
    }

    private PlanetOption option(PlanetPlan plan) {
        PlanetItem item = situation.chains().item(plan.typeId());
        return new PlanetOption(item, situation.chains().tier(plan.typeId()), plan,
                selling.prices().price(plan.typeId(), selling.price()), selling.prices().soldPerDay(plan.typeId()),
                selling.doubt(plan));
    }

    public Optional<Chosen> chosen() {
        Integer product = setup.productId();
        if (product == null || situation.chains().recipe(product) == null) {
            return Optional.empty();
        }
        PlanetPlan plan = setup.perDay() == null ? planner.most(product)
                : planner.forAmount(product, setup.perDay());
        PlanetAdvisor advisor = new PlanetAdvisor(service, situation, area, setup, market);
        return Optional.of(new Chosen(option(plan), advisor.advice(plan), advisor.nearest(plan)));
    }
}
