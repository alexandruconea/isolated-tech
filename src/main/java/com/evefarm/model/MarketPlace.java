package com.evefarm.model;

public record MarketPlace(long id, String name, long regionId) {

    public static final MarketPlace JITA = of(TradeHub.JITA);

    public static MarketPlace of(TradeHub hub) {
        return new MarketPlace(hub.stationId(), hub.label(), hub.regionId());
    }

    public static MarketPlace region(long regionId, String name) {
        return new MarketPlace(regionId, name, regionId);
    }

    public boolean isRegion() {
        return id == regionId;
    }

    @Override
    public String toString() {
        return isRegion() ? name + " (region)" : name;
    }
}
