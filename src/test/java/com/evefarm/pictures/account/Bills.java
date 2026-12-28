package com.evefarm.pictures.account;

final class Bills {

    private static final int DAYS = 30;
    private static final double BUDGET = 5e8;

    static void write(Book book, Journals journals) {
        for (int day = 0; day < DAYS; day++) {
            if (day % 2 == 0) {
                journals.pay(Pilot.SABLE, book.ago(day + 0.31), "planetary_export_tax", book.between(1.1e6, 5.2e6),
                        Pilot.CORPORATION, "Planetary Export Tax: Osmon");
                journals.pay(Pilot.SABLE, book.ago(day + 0.32), "planetary_import_tax", book.between(2e5, 9e5),
                        Pilot.CORPORATION, "Planetary Import Tax: Osmon");
            }
            if (day % 5 == 1) {
                journals.pay(Pilot.DMITRI, book.ago(day + 0.4), "industry_job_tax", book.between(8e5, 6e6),
                        Pilot.CORPORATION, "");
            }
            if (day % 6 == 2) {
                journals.receive(Pilot.TOVAN, book.ago(day + 0.2), "bounty_prizes", book.between(6e6, 21e6),
                        People.CONCORD, "[r] Tovan Reyes got bounty prizes for killing pirates in Tama");
            }
            if (day % 9 == 4) {
                journals.pay(Pilot.KESSA, book.ago(day + 0.15), "player_donation", BUDGET, Pilot.DMITRI.id(),
                        "Mineral budget");
                journals.receive(Pilot.DMITRI, book.ago(day + 0.15), "player_donation", BUDGET, Pilot.KESSA.id(),
                        "Mineral budget");
            }
        }
    }

    private Bills() {
    }
}
