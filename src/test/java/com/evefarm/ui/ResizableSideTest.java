package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.MouseEvent;

import static com.evefarm.ui.scale.ScaledLook.scale;
import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(ScaledLook.class)
class ResizableSideTest {

    private static final String KEY = "side";

    private Database database;
    private SettingsDao settings;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    private ResizableSide opened() {
        JPanel page = Scale.drawnElsewhere(new JPanel(new BorderLayout()));
        page.setSize(1500, 500);
        ResizableSide side = new ResizableSide(new JPanel(), 200, settings, KEY);
        page.add(side, BorderLayout.EAST);
        return side;
    }

    private static int width(ResizableSide side) {
        return side.getPreferredSize().width;
    }

    private static void drag(ResizableSide side, int from, int to) {
        Component edge = ((BorderLayout) side.getLayout()).getLayoutComponent(BorderLayout.WEST);
        mouse(edge, MouseEvent.MOUSE_PRESSED, from);
        mouse(edge, MouseEvent.MOUSE_DRAGGED, to);
        mouse(edge, MouseEvent.MOUSE_RELEASED, to);
    }

    private static void mouse(Component edge, int what, int x) {
        edge.dispatchEvent(new MouseEvent(edge, what, 0, 0, 0, 0, x, 0, 1, false, MouseEvent.BUTTON1));
    }

    @Test
    void aSideMadeWiderGrowsWithTheAppAndIsRememberedAsItIsAt100() {
        ResizableSide side = opened();
        assertEquals(208, width(side));

        drag(side, 700, 600);
        assertEquals(308, width(side));
        assertEquals("300", settings.get(KEY).orElseThrow());

        scale(200);
        assertEquals(616, width(side));
        assertEquals(616, width(opened()));

        drag(side, 700, 500);
        assertEquals("400", settings.get(KEY).orElseThrow());
        scale(100);
        assertEquals(408, width(opened()));
    }

    @Test
    void aSideThatWasNeverDraggedIsAsNarrowAsItCanBe() {
        scale(150);
        assertEquals(312, width(opened()));
    }
}
