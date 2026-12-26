package com.evefarm.model;

public record PlanetRoute(long routeId, long sourcePinId, long destinationPinId, int typeId, long quantity) {
}
