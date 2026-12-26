package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.SellingFees;
import com.evefarm.model.TradeHub;
import com.evefarm.ui.PriceTerms.Keys;
import com.evefarm.ui.PriceTerms.Terms;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceTermsTest {

    private static final Keys KEYS =
            new Keys(SettingsDao.PLANET_MARKET, SettingsDao.PLANET_PRICE, SettingsDao.PLANET_AFTER_FEES);

    private final Database database = new Database(":memory:");
    private final List<String> events = new ArrayList<>();
    private SettingsDao settings;
    private PriceTerms terms;

    @BeforeEach
    void setUp() throws Exception {
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        SwingUtilities.invokeAndWait(() -> terms = new PriceTerms(settings, KEYS,
                again -> events.add(again ? "read again" : "read"), () -> events.add("changed")));
    }

    @AfterEach
    void close() {
        database.close();
    }

    @Test
    void theUsualOnesAreWhatWasPaidInJitaAfterFees() {
        assertEquals(new Terms(MarketPrice.TRADED, true), PriceTerms.savedTerms(settings, KEYS));
        assertEquals(MarketPlace.JITA, PriceTerms.savedPlace(settings, KEYS));
        assertEquals(new Terms(MarketPrice.TRADED, true), terms.terms());
        assertEquals(List.of(), events);
    }

    @Test
    void whatIsChosenIsSavedAndCanBeReadByAnotherPage() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ((JComboBox<?>) terms.price()).setSelectedItem(MarketPrice.BUY_MAX);
            ((JCheckBox) terms.fees()).doClick();
            terms.refresh().doClick();
        });

        assertEquals(List.of("changed", "changed", "read again"), events);
        assertEquals(new Terms(MarketPrice.BUY_MAX, false), PriceTerms.savedTerms(settings, KEYS));
    }

    @Test
    void whatAnotherPageSavedIsShownWithoutChangingAnything() throws Exception {
        settings.set(KEYS.market(), String.valueOf(MarketPlace.of(TradeHub.AMARR).id()));
        settings.set(KEYS.price(), MarketPrice.SELL_MIN.name());
        settings.set(KEYS.afterFees(), "false");

        SwingUtilities.invokeAndWait(terms::reload);

        assertEquals(new Terms(MarketPrice.SELL_MIN, false), terms.terms());
        assertEquals("Amarr", terms.place().name());
        assertEquals(List.of(), events);
    }

    @Test
    void theFeesOnlyCountWhenTheyAreWanted() {
        SellingFees fees = new SellingFees(null, 0.04, 0.02);

        assertEquals(0, new Terms(MarketPrice.TRADED, false).fees(fees));
        double selling = new Terms(MarketPrice.SELL_MIN, true).fees(fees);
        double toBuyers = new Terms(MarketPrice.BUY_MAX, true).fees(fees);
        assertTrue(selling > toBuyers && toBuyers > 0, selling + " and " + toBuyers);
    }
}
