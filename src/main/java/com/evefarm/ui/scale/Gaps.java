package com.evefarm.ui.scale;

import javax.swing.Box;
import javax.swing.JComponent;
import java.awt.Dimension;
import java.util.function.IntSupplier;
import java.util.stream.Stream;

import static com.evefarm.ui.scale.Scale.px;

public final class Gaps {

    public static Box.Filler across(int width) {
        return new Gap(() -> px(width), () -> 0);
    }

    public static Box.Filler down(int height) {
        return new Gap(() -> 0, () -> px(height));
    }

    public static Box.Filler asHighAs(JComponent... parts) {
        return new Gap(() -> 0, () -> Stream.of(parts).mapToInt(part -> part.getPreferredSize().height).max()
                .orElse(0));
    }

    private static final class Gap extends Box.Filler {

        private final IntSupplier across;
        private final IntSupplier down;

        private Gap(IntSupplier across, IntSupplier down) {
            super(new Dimension(), new Dimension(), new Dimension());
            this.across = across;
            this.down = down;
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(across.getAsInt(), down.getAsInt());
        }

        @Override
        public Dimension getMaximumSize() {
            Dimension size = getPreferredSize();
            return new Dimension(size.width == 0 ? Short.MAX_VALUE : size.width,
                    size.height == 0 ? Short.MAX_VALUE : size.height);
        }
    }

    private Gaps() {
    }
}
