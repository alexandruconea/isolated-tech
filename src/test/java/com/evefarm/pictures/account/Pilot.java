package com.evefarm.pictures.account;

public enum Pilot {

    NYX(90_000_001, "Nyx Halloran", 3.418e9, "Motsu"),
    KESSA(90_000_003, "Kessa Tarrowin", 8.236e9, "Amarr"),
    DMITRI(90_000_009, "Dmitri Kast", 2.284e9, "Perimeter"),
    SABLE(90_000_004, "Sable Renn", 7.12e8, "Osmon"),
    TOVAN(90_000_014, "Tovan Reyes", 1.346e9, "Tama");

    static final long CORPORATION = 98_000_001;

    private final long id;
    private final String fullName;
    private final double wallet;
    private final String system;

    Pilot(long id, String fullName, double wallet, String system) {
        this.id = id;
        this.fullName = fullName;
        this.wallet = wallet;
        this.system = system;
    }

    public long id() {
        return id;
    }

    public String system() {
        return system;
    }

    String fullName() {
        return fullName;
    }

    double wallet() {
        return wallet;
    }
}
