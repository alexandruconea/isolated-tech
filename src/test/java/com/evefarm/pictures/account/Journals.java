package com.evefarm.pictures.account;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

final class Journals {

    private static final String ENTRIES = """
            wallet_journal_entry (character_id, entry_id, date, ref_type, amount, balance, description,
            first_party_id, second_party_id)""";
    private static final long FIRST_ENTRY = 21_400_000_000L;
    private static final long ENTRIES_OF_A_PILOT = 100_000;
    private static final double NEVER_BELOW = 4e7;

    private record Payment(Instant at, String kind, double amount, String text, long from, long to) {
    }

    private final Map<Pilot, List<Payment>> payments = new EnumMap<>(Pilot.class);
    private final Book book;

    Journals(Book book) {
        this.book = book;
    }

    void receive(Pilot pilot, Instant at, String kind, double amount, long from, String text) {
        note(pilot, new Payment(at, kind, Book.cents(amount), text, from, pilot.id()));
    }

    void pay(Pilot pilot, Instant at, String kind, double amount, long to, String text) {
        note(pilot, new Payment(at, kind, Book.cents(-amount), text, pilot.id(), to));
    }

    private void note(Pilot pilot, Payment payment) {
        payments.computeIfAbsent(pilot, ignored -> new ArrayList<>()).add(payment);
    }

    void write() {
        payments.forEach((pilot, noted) -> {
            double balance = pilot.wallet();
            long entry = FIRST_ENTRY + (pilot.ordinal() + 1) * ENTRIES_OF_A_PILOT;
            noted.sort(Comparator.comparing(Payment::at).reversed());
            for (Payment payment : noted) {
                book.add(ENTRIES, pilot, entry--, payment.at(), payment.kind(), payment.amount(), Book.cents(balance),
                        payment.text(), payment.from(), payment.to());
                balance -= payment.amount();
                if (balance < NEVER_BELOW) {
                    balance += book.between(3e8, 9e8);
                }
            }
        });
    }
}
