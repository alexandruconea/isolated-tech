package com.evefarm.ui;

import com.evefarm.service.MarketComparison.Cell;
import com.evefarm.ui.column.Isk;
import com.evefarm.ui.column.TableStyler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JComponent;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.image.BufferedImage;

import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(DenkLook.class)
class ComparedPriceCellsTest {

    private static final int WIDTH = 160;
    private static final int HEIGHT = 26;
    private static final double SMOOTH_EDGE = 1;

    private static int endOfTheText(JTable table, int column) {
        JComponent cell = (JComponent) table.prepareRenderer(table.getCellRenderer(0, column), 0, column);
        BufferedImage picture = DenkLook.picture(cell, WIDTH, HEIGHT);
        for (int x = WIDTH - 1; x > 0; x--) {
            for (int y = 0; y < HEIGHT; y++) {
                if (picture.getRGB(x, y) != picture.getRGB(0, 0)) {
                    return x;
                }
            }
        }
        return 0;
    }

    @Test
    void aPriceEndsWhereTheOtherNumbersOfTheTableEnd() {
        ComparedPrice price = ComparedPrice.of(new Cell(20.0, null, null, null), "Jita", "Jita");
        runInTheWindow(() -> {
            JTable table = new JTable(new DefaultTableModel(new Object[][]{{Isk.of(20.0), price}},
                    new Object[]{"Price", "Jita"}) {
                @Override
                public Class<?> getColumnClass(int column) {
                    return column == 0 ? Isk.class : ComparedPrice.class;
                }
            });
            TableStyler.style(table);
            ComparedPriceCells.install(table);

            assertEquals(endOfTheText(table, 0), endOfTheText(table, 1), SMOOTH_EDGE);
        });
    }
}
