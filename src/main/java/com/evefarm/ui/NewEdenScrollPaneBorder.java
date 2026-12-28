package com.evefarm.ui;

import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.formdev.flatlaf.ui.FlatScrollPaneBorder;

public final class NewEdenScrollPaneBorder extends FlatScrollPaneBorder {

    public NewEdenScrollPaneBorder() {
        focusedBorderColor = UiColors.blend(Icons.accent(), UiColors.themed("Table.background", focusedBorderColor),
                0.4);
    }
}
