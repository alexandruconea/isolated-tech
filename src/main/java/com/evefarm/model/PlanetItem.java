package com.evefarm.model;

public record PlanetItem(int typeId, String name, int groupId, double volume, double capacity) {

    public static final int COMMAND_CENTER_GROUP = 1027;
    public static final int FACTORY_GROUP = 1028;
    public static final int STORAGE_GROUP = 1029;
    public static final int LAUNCHPAD_GROUP = 1030;
    public static final int EXTRACTOR_CONTROL_GROUP = 1063;

    public boolean isStorage() {
        return capacity > 0;
    }

    public boolean isExtractor() {
        return groupId == EXTRACTOR_CONTROL_GROUP;
    }
}
