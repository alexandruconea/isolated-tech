package com.evefarm.ui;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.JTable;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SameTopTest {

    private static final class Side extends JPanel {

        private final JPanel above = new JPanel(new BorderLayout());
        private final JPanel content = new JPanel();
        private final JTable table = new JTable();

        private Side(int height) {
            super(new BorderLayout());
            above.add(content);
            add(above, BorderLayout.NORTH);
            add(table, BorderLayout.CENTER);
            high(height);
        }

        private void high(int height) {
            content.setPreferredSize(new Dimension(10, height));
        }
    }

    private final JPanel page = new JPanel(new GridLayout(1, 2));
    private final Side left = new Side(30);
    private final Side right = new Side(50);

    @BeforeEach
    void setUp() {
        runInTheWindow(() -> {
            page.add(left);
            page.add(right);
            page.setSize(400, 300);
            SameTop.of(page, left.above, left.table, right.above, right.table);
        });
        settle();
    }

    private void settle() {
        for (int round = 0; round < 4; round++) {
            runInTheWindow(() -> {
                page.doLayout();
                for (Component side : page.getComponents()) {
                    side.doLayout();
                }
            });
        }
    }

    private void tablesStartAt(int leftTop, int rightTop) {
        settle();
        assertEquals(leftTop, inTheWindow(left.table::getY));
        assertEquals(rightTop, inTheWindow(right.table::getY));
    }

    @Test
    void theShorterOneIsLowered() {
        tablesStartAt(50, 50);

        runInTheWindow(() -> left.high(80));
        tablesStartAt(80, 80);

        runInTheWindow(() -> {
            left.high(20);
            right.high(40);
        });
        tablesStartAt(40, 40);
    }

    @Test
    void aTableWithNoneBesideItIsNotLowered() {
        runInTheWindow(() -> page.remove(right));
        settle();
        assertEquals(30, inTheWindow(left.table::getY));

        runInTheWindow(() -> left.high(70));
        settle();
        runInTheWindow(() -> page.add(right));
        tablesStartAt(70, 70);
    }
}
