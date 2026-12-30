package com.evefarm.ui.base;

import com.evefarm.ui.scale.Scale;
import com.evefarm.ui.scale.ScaledLook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.swing.JComboBox;
import javax.swing.JTextField;
import java.awt.Dimension;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComboSizingTest {

    @Test
    void everyDropdownHasTheHeightOfTheOneWithTheMainCharacterStar() {
        JComboBox<String> character = new JComboBox<>(new String[]{"Malpais Legate"});
        character.setRenderer(MainCharacterMarks.comboRenderer(() -> "Malpais Legate"));
        int withStar = character.getPreferredSize().height;
        JComboBox<String> tier = new JComboBox<>(new String[]{"T3 Fierce"});
        JTextField notes = new JTextField(20);

        ComboSizing.names(character);
        ComboSizing.options(tier);
        ComboSizing.input(notes);

        assertTrue(ComboSizing.height() >= withStar, "the star must fit");
        assertEquals(ComboSizing.height(), character.getPreferredSize().height);
        assertEquals(ComboSizing.height(), tier.getPreferredSize().height);
        assertEquals(ComboSizing.height(), notes.getPreferredSize().height);
    }

    @Test
    void namesShareOneWidthAndShortListsKeepRoomForTheirText() {
        JComboBox<String> corporation = new JComboBox<>(new String[]{"Corporate Police Force"});
        JComboBox<String> groupBy = new JComboBox<>(new String[]{"Tier", "Filament", "Fleet"});
        int natural = groupBy.getPreferredSize().width;

        ComboSizing.names(corporation);
        ComboSizing.options(groupBy);

        assertEquals(ComboSizing.NAME_WIDTH, corporation.getPreferredSize().width);
        assertEquals(ComboSizing.NAME_WIDTH, corporation.getMaximumSize().width);
        assertEquals(natural + 12, groupBy.getPreferredSize().width);
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void aWidthThatWasSetInALargerAppIsNotEnlargedTwice() {
        ScaledLook.scale(150);
        JComboBox<String> list = new JComboBox<>(new String[]{"Tier"});
        list.setPreferredSize(new Dimension(300, 30));
        JTextField notes = new JTextField();
        notes.setPreferredSize(new Dimension(150, 30));
        ComboSizing.options(list);
        ComboSizing.input(notes);
        assertEquals(List.of(318, 150), List.of(list.getPreferredSize().width, notes.getPreferredSize().width));

        ScaledLook.scale(100);
        assertEquals(List.of(212, 100), List.of(list.getPreferredSize().width, notes.getPreferredSize().width));
    }

    @Test
    @ExtendWith(ScaledLook.class)
    void shortListsHaveRoomForTheirTextInALargerApp() {
        JComboBox<String> list = new JComboBox<>(new String[]{"Tier", "Filament", "Fleet"});
        JComboBox<String> measured = Scale.drawnElsewhere(new JComboBox<>(new String[]{"Tier", "Filament", "Fleet"}));
        JComboBox<String> name = new JComboBox<>(new String[]{"Malpais Legate"});
        ComboSizing.options(list);
        ComboSizing.names(name);
        int before = list.getPreferredSize().width;

        ScaledLook.scale(150);
        assertEquals(measured.getPreferredSize().width + 18, list.getPreferredSize().width);
        assertEquals(new Dimension(330, ComboSizing.height()), name.getPreferredSize());

        ScaledLook.scale(100);
        assertEquals(before, list.getPreferredSize().width);
    }
}
