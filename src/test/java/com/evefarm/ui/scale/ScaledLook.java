package com.evefarm.ui.scale;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.util.UIScale;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import static com.evefarm.util.Elsewhere.runInTheWindow;

public final class ScaledLook implements BeforeEachCallback, AfterEachCallback {

    private LookAndFeel ofTheOtherTests;

    @Override
    public void beforeEach(ExtensionContext context) {
        synchronized (Followers.NUMBERS) {
            Followers.NUMBERS.clear();
        }
        ofTheOtherTests = UIManager.getLookAndFeel();
        install(new FlatDarkLaf());
    }

    @Override
    public void afterEach(ExtensionContext context) {
        runInTheWindow(() -> UIScale.setZoomFactor(1));
        install(ofTheOtherTests);
    }

    private static void install(LookAndFeel look) {
        runInTheWindow(() -> {
            try {
                UIManager.setLookAndFeel(look);
            } catch (UnsupportedLookAndFeelException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    public static void scale(int percent) {
        runInTheWindow(() -> Renewal.to(percent / 100f));
    }
}
