package com.evefarm.esi.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.stream.Stream;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FuzzworkAggregateDto(
        @JsonProperty("buy") Side buy,
        @JsonProperty("sell") Side sell
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Side(
            @JsonProperty("weightedAverage") String weightedAverage,
            @JsonProperty("max") String max,
            @JsonProperty("min") String min,
            @JsonProperty("median") String median,
            @JsonProperty("volume") String volume,
            @JsonProperty("percentile") String percentile,
            @JsonProperty("orderCount") String orderCount
    ) {

        public boolean hasPrice() {
            return Stream.of(weightedAverage, max, min, median, percentile).anyMatch(Side::isPrice);
        }

        private static boolean isPrice(String text) {
            try {
                return text != null && Double.parseDouble(text) > 0;
            } catch (NumberFormatException e) {
                return false;
            }
        }
    }
}
