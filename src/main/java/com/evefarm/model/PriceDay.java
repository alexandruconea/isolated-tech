package com.evefarm.model;

import java.time.LocalDate;

public record PriceDay(LocalDate day, double average, double highest, double lowest, long volume, long orders) {
}
