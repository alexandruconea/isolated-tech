package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JPanel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class StarMapChoicesTest {

    @Test
    void theListSaysWhatItsColorsMeanAndShowsAllOfThemAtOnce() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        SettingsDao settings = new SettingsDao(database);
        settings.set(SettingsDao.STAR_MAP_LAYER, StarMapLayer.SOVEREIGNTY.name());
        JPanel toolbar = new JPanel();
        new StarMapChoices(settings, mock(StarMapChoices.Page.class)).parts().forEach(toolbar::add);
        JComboBox<?> layers = Parts.all(toolbar, JComboBox.class).getFirst();
        assertEquals(StarMapLayer.SOVEREIGNTY.description(), layers.getToolTipText());
        assertTrue(layers.getMaximumRowCount() >= layers.getItemCount(), "nothing to scroll");

        layers.setSelectedItem(StarMapLayer.INCURSIONS);

        assertEquals(StarMapLayer.INCURSIONS.description(), layers.getToolTipText());
    }
}
