package com.evefarm.model;

public record OreMaterial(int typeId, String name, double volume, int groupId) {

    public static final int MINERALS = 18;
    public static final int ICE_PRODUCTS = 423;
    public static final int MOON_MATERIALS = 427;
}
