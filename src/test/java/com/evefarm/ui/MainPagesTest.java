package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MainPagesTest {

    private final AppContext appContext = SavedMarket.open();
    private MainPages pages;

    private void open() {
        pages = inTheWindow(() -> {
            MainPages opened = new MainPages(null, appContext, (caption, text) -> {
            });
            opened.open();
            return opened;
        });
    }

    private List<String> made() {
        return inTheWindow(() -> Parts.all(pages.tabs().content(), TabPanel.class).stream()
                .filter(page -> !(page instanceof SubTabs || page instanceof LazyPage))
                .map(page -> page.getClass().getSimpleName()).toList());
    }

    @Test
    void onlyThePageYouSeeIsMade() {
        open();
        assertEquals(List.of("ValuesPanel"), made());

        inTheWindow(() -> {
            pages.onDataUpdated();
            pages.onCharactersChanged();
            return null;
        });
        assertEquals(List.of("ValuesPanel"), made());
    }

    @Test
    void aPageOpenedFromAnotherOneIsTheOnlyOneMadeInItsGroup() {
        open();

        SubTabs mining = inTheWindow(() -> {
            pages.showPriceHistory(SavedMarket.RIFTER);
            return (SubTabs) pages.tabs().selected();
        });

        assertEquals("priceHistory", mining.selectedPage().key());
        assertEquals(List.of("ValuesPanel", "PriceHistoryPanel"), made());
    }

    @Test
    void theMapIsMadeAtOnceWhenItWasLeftOverTheGame() {
        appContext.settingsDao.set(SettingsDao.STAR_MAP_OVERLAY, "ON=true\nAT_START=false");

        open();

        assertEquals(List.of("ValuesPanel", "StarMapPanel"), made());
    }
}
