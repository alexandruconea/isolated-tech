package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PlanetLayoutDto(
        @JsonProperty("pins") List<Pin> pins,
        @JsonProperty("routes") List<Route> routes
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Pin(
            @JsonProperty("pin_id") long pinId,
            @JsonProperty("type_id") int typeId,
            @JsonProperty("contents") List<Content> contents,
            @JsonProperty("install_time") String installTime,
            @JsonProperty("expiry_time") String expiryTime,
            @JsonProperty("last_cycle_start") String lastCycleStart,
            @JsonProperty("schematic_id") Integer schematicId,
            @JsonProperty("factory_details") Factory factory,
            @JsonProperty("extractor_details") Extractor extractor
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Content(@JsonProperty("type_id") int typeId, @JsonProperty("amount") long amount) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Factory(@JsonProperty("schematic_id") Integer schematicId) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Extractor(
            @JsonProperty("cycle_time") Integer cycleTime,
            @JsonProperty("product_type_id") Integer productTypeId,
            @JsonProperty("qty_per_cycle") Integer quantityPerCycle,
            @JsonProperty("heads") List<Head> heads
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Head(@JsonProperty("head_id") int headId) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Route(
            @JsonProperty("route_id") long routeId,
            @JsonProperty("source_pin_id") long sourcePinId,
            @JsonProperty("destination_pin_id") long destinationPinId,
            @JsonProperty("content_type_id") int contentTypeId,
            @JsonProperty("quantity") double quantity
    ) {
    }
}
