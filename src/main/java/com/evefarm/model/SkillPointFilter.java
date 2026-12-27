package com.evefarm.model;

public record SkillPointFilter(boolean enabled, long minimumSp) {

    public static final SkillPointFilter AT_FIRST = new SkillPointFilter(true, 0);
}
