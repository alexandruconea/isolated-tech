package com.evefarm.model;

public record MarketPlace(long id, String name, long regionId) {

    public static final MarketPlace JITA = of(TradeHub.JITA);
    public static final int PLEX = 44_992;
    private static final MarketPlace NEW_EDEN = region(19_000_001L, "New Eden");

    public static MarketPlace of(TradeHub hub) {
        return new MarketPlace(hub.stationId(), hub.label(), hub.regionId());
    }

    public static MarketPlace region(long regionId, String name) {
        return new MarketPlace(regionId, name, regionId);
    }

    public static boolean isSoldEverywhere(int typeId) {
        return typeId == PLEX;
    }

    public static long regionWhereSold(int typeId, long regionId) {
        return isSoldEverywhere(typeId) ? NEW_EDEN.regionId() : regionId;
    }

    public MarketPlace whereSold(int typeId) {
        return isSoldEverywhere(typeId) ? NEW_EDEN : this;
    }

    public boolean isRegion() {
        return id == regionId;
    }

    @Override
    public String toString() {
        return isRegion() ? name + " (region)" : name;
    }
}
