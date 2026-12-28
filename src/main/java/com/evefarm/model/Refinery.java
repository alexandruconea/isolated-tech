package com.evefarm.model;

public enum Refinery {
    STATION("NPC station", 0, 0, false),
    ATHANOR("Athanor", 0.02, 0.04, true),
    TATARA("Tatara", 0.055, 0.10, true),
    MOREAU("'Moreau' Fortizar", 0.01, 0, true),
    PROMETHEUS("'Prometheus' Fortizar", 0.02, 0, true),
    OTHER("Another structure", 0, 0, true);

    private final String label;
    private final double bonus;
    private final double gasBonus;
    private final boolean structure;

    Refinery(String label, double bonus, double gasBonus, boolean structure) {
        this.label = label;
        this.bonus = bonus;
        this.gasBonus = gasBonus;
        this.structure = structure;
    }

    public double bonus() {
        return bonus;
    }

    public double gasBonus() {
        return gasBonus;
    }

    public boolean isStructure() {
        return structure;
    }

    @Override
    public String toString() {
        return label;
    }

    public enum Rig {
        NONE("None", 0.50),
        T1("T1", 0.51),
        T2("T2", 0.53);

        private final String label;
        private final double baseYield;

        Rig(String label, double baseYield) {
            this.label = label;
            this.baseYield = baseYield;
        }

        public double baseYield(Location location) {
            return this == NONE ? baseYield : baseYield * location.rigStrength;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum Location {
        HIGH("High-sec", 1.0),
        LOW("Low-sec", 1.06),
        NULL("Null-sec or wormhole", 1.12);

        private final String label;
        private final double rigStrength;

        Location(String label, double rigStrength) {
            this.label = label;
            this.rigStrength = rigStrength;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum Implant {
        NONE("None", 0),
        RX_801("RX-801, 1%", 0.01),
        RX_802("RX-802, 2%", 0.02),
        RX_804("RX-804, 4%", 0.04);

        private final String label;
        private final double bonus;

        Implant(String label, double bonus) {
            this.label = label;
            this.bonus = bonus;
        }

        public double bonus() {
            return bonus;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
