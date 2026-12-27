package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.base.SharedClipboard;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;

import java.awt.datatransfer.StringSelection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PasteBoxTest {

    @Test
    void thePasteButtonSaysWhenNothingCouldBeRead() {
        SettingsDao settings = mock(SettingsDao.class);
        when(settings.getOrDefault(any(), any())).thenReturn("Pyerite 5");
        PasteBox box = new PasteBox(settings, "refining.pile", "What you have", "", text -> { });
        SharedClipboard clipboard = new SharedClipboard(0);
        clipboard.setContents(new StringSelection("Tritanium 10"), null);
        clipboard.busy(1);

        try (LogLines log = new LogLines(PasteBox.class.getName())) {
            box.paste(clipboard);
            assertEquals(1, log.all().size());
        }
        assertEquals("Pyerite 5", box.text());
        assertTrue(Parts.texts(box).contains("Couldn't read what you copied. Try again."), Parts.texts(box)::toString);
        box.paste(clipboard);
        assertEquals("Tritanium 10", box.text());
    }
}
