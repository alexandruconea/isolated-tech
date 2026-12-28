package com.evefarm.ui;

import com.evefarm.model.MarketTree.Group;
import com.evefarm.ui.base.Mouse;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.evefarm.model.MarketTreeFixture.FRIGATES;
import static com.evefarm.model.MarketTreeFixture.SHIPS;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GroupPathTest {

    @Test
    void aClickOnAGroupOfThePathOpensIt() {
        List<Group> opened = new ArrayList<>();
        runInTheWindow(() -> {
            GroupPath path = new GroupPath(opened::add);
            path.show(List.of(SHIPS, FRIGATES));
            path.setSize(400, 20);
            assertEquals("Ships > Frigates", path.getText());
            int first = path.getFontMetrics(path.getFont()).stringWidth("Ships");
            int second = path.getFontMetrics(path.getFont()).stringWidth("Ships > ");

            Mouse.click(path, Mouse.at(2, 5), 1);
            Mouse.click(path, Mouse.at(first + 2, 5), 1);
            Mouse.click(path, Mouse.at(second + 2, 5), 1);
            Mouse.click(path, Mouse.at(390, 5), 1);
            Mouse.move(path, Mouse.at(second + 2, 5));
            assertEquals("Show everything in Frigates", path.getToolTipText());

            path.show(List.of());
            assertEquals(" ", path.getText());
            Mouse.click(path, Mouse.at(2, 5), 1);
        });

        assertEquals(List.of(SHIPS, FRIGATES), opened);
    }
}
