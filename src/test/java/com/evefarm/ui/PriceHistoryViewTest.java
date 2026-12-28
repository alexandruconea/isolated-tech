package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.PriceDay;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PriceHistoryService;
import com.evefarm.service.SavedFilterService;
import com.evefarm.service.TableServices;
import com.evefarm.ui.Figures.Figure;
import com.evefarm.ui.PriceDaysTableModel.Line;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PriceHistoryViewTest {

    private static final MarketPlace THE_FORGE = MarketPlace.region(10_000_002, "The Forge");
    private static final LocalDate FIRST = LocalDate.of(2026, 11, 1);
    private static final List<PriceDay> DAYS = IntStream.range(0, 40)
            .mapToObj(i -> new PriceDay(FIRST.plusDays(i), i < 33 ? 100 : 110, 120, 90, 3_000, 10)).toList();

    private static MarketQuote quote(Double sell, Double buy, int sellOrders, int buyOrders) {
        return new MarketQuote(34, sell, sell, sell, sell, buy, buy, buy, buy, 1, 1, sellOrders, buyOrders,
                Instant.EPOCH);
    }

    private static List<String> lines(List<Figure> figures) {
        return figures.stream().map(figure -> figure.label() + " | " + figure.value() + " | " + figure.note()).toList();
    }

    @Test
    void theFiguresSumUpThePriceAndTheOrders() {
        assertEquals(List.of("Average price | 110.00 ISK | on Dec 10",
                "In 7 days | +10.0% | from 100.00",
                "In 30 days | +10.0% | from 100.00",
                "Lowest and highest | 100 - 110 | in 2 weeks",
                "Sold a day | 3K | 330K ISK",
                "Lowest sell order | 112.00 ISK | 1 order",
                "Highest buy order | 105.00 ISK | 6.3% lower"),
                lines(PriceHistoryView.figures(DAYS, quote(112.0, 105.0, 1, 7), PricePeriod.TWO_WEEKS, THE_FORGE)));
    }

    @Test
    void whatIsNotKnownIsLeftOut() {
        assertEquals(List.of(), PriceHistoryView.figures(List.of(), null, PricePeriod.ALL, THE_FORGE));
        assertEquals(List.of("Highest buy order | 105.00 ISK | 7 orders"),
                lines(PriceHistoryView.figures(List.of(), quote(null, 105.0, 0, 7), PricePeriod.ALL, THE_FORGE)));
        assertEquals("In 30 days | - | no price then",
                lines(PriceHistoryView.figures(DAYS.subList(0, 9), null, PricePeriod.ALL, THE_FORGE)).get(2));
    }

    @Test
    void aBuyOrderCanBeAboveTheCheapestSellOrderOfAnotherStation() {
        assertEquals("Highest buy order | 120.00 ISK | 20.0% higher",
                lines(PriceHistoryView.figures(List.of(), quote(100.0, 120.0, 3, 7), PricePeriod.ALL, THE_FORGE))
                        .get(1));
    }

    @Test
    void theDaysAreListedNewestFirstWithTheirChange() {
        List<Line> lines = PriceDaysTableModel.newestFirst(DAYS.subList(31, 34));

        assertEquals(List.of(FIRST.plusDays(33), FIRST.plusDays(32), FIRST.plusDays(31)),
                lines.stream().map(line -> line.day().day()).toList());
        assertEquals(0.1, lines.getFirst().change(), 1e-9);
        assertEquals(0, lines.get(1).change(), 1e-9);
        assertNull(lines.getLast().change(), "there is no day before it");
        assertEquals(List.of(), PriceDaysTableModel.newestFirst(List.of()));
    }

    @Test
    void theChoicesThatDoNotFitOnALineGoToTheNextOne() {
        SettingsDao settings = mock(SettingsDao.class);
        when(settings.getEnum(any(), any())).thenReturn(Optional.empty());
        when(settings.getOrDefault(any(), any())).thenReturn("");
        PriceHistoryView view = inTheWindow(() -> new PriceHistoryView(new TableServices(
                mock(TableColumnStateDao.class), mock(SavedFilterService.class), mock(ItemIconService.class)), settings,
                mock(PriceHistoryService.class), PriceHistoryView.Quotes.NONE));

        runInTheWindow(() -> {
            view.setSize(220, 500);
            for (int pass = 0; pass < 3; pass++) {
                Parts.layOut(view);
            }
            for (String choice : List.of("2 weeks", "3 months", "6 months", "1 year", "All", "Hide outliers")) {
                AbstractButton button = Parts.button(view, choice);
                assertEquals(button.getSize(), button.getVisibleRect().getSize(), choice);
            }
            assertTrue(Parts.button(view, "All").getY() > Parts.button(view, "2 weeks").getY());
        });
    }
}
