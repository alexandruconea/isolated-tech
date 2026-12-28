package com.evefarm.pictures;

import com.evefarm.AppLook;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;

final class Letters {

    static Font font(String weight, float size) throws IOException {
        try (InputStream in = AppLook.class.getResourceAsStream("/fonts/IBMPlexSans-" + weight + ".ttf")) {
            return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(size);
        } catch (FontFormatException e) {
            throw new IOException("Couldn't read the letters", e);
        }
    }

    private Letters() {
    }
}
