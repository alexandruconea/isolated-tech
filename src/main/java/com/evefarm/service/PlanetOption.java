package com.evefarm.service;

import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetTier;

public record PlanetOption(PlanetItem item, PlanetTier tier, PlanetPlan plan, Double price, Double soldPerDay,
                           String doubt) {

    public boolean isAllHere() {
        return plan.isPossible() && plan.notHere().isEmpty();
    }

    public Double profitPerColony() {
        Double profit = plan.money().profit();
        return profit == null || !plan.isPossible() ? null : profit / plan.colonies().size();
    }

    public Double daysToPayBack() {
        Double profit = plan.money().profit();
        return profit == null || profit <= 0 ? null : plan.money().setup() / profit;
    }

    public Double shareOfMarket() {
        return soldPerDay == null || soldPerDay <= 0 ? null : plan.perDay() / soldPerDay;
    }
}
