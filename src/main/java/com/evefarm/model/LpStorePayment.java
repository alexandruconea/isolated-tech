package com.evefarm.model;

import java.time.Instant;

public record LpStorePayment(long characterId, long entryId, Instant date, double amount, long corporationId) {
}
