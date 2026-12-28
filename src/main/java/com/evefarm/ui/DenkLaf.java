package com.evefarm.ui;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.util.FontUtils;

public final class DenkLaf extends FlatDarkLaf {

    public static final String NAME = "Denk";

    static final String FONT = "IBM Plex Sans";

    public DenkLaf() {
        FontUtils.registerFontFamilyLoader(FONT, DenkLaf::loadFont);
    }

    private static void loadFont() {
        FontUtils.installFont(DenkLaf.class.getResource("/fonts/IBMPlexSans-Regular.ttf"));
        FontUtils.installFont(DenkLaf.class.getResource("/fonts/IBMPlexSans-Bold.ttf"));
    }

    @Override
    public String getName() {
        return NAME;
    }
}
