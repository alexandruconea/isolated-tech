package com.evefarm.ui;

import com.evefarm.model.TradeHub;
import com.evefarm.service.TradeHubService.Row;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HubPricesTableModelTest {

    private static Row row(TradeHub hub, Double sell, Double buy) {
        return new Row(hub, null, sell, sell == null ? 0 : 1_000, buy, 20, 12.5, null, null, null);
    }

    private static Row failed(TradeHub hub) {
        return new Row(hub, null, null, 0, null, 0, null, null, null, "no answer");
    }

    @Test
    void aHubShowsWhatItAsksAndPays() {
        HubPricesTableModel model = new HubPricesTableModel();
        model.setRows(List.of(row(TradeHub.JITA, 200.0, 150.0), failed(TradeHub.HEK)));

        assertEquals(List.of("Jita", "200.00", "1,000", "150.00", "20", "25.0%", "13"), cells(model, 0));
        assertEquals(List.of("Hek", "", "", "", "", "", ""), cells(model, 1));
    }

    private static List<String> cells(HubPricesTableModel model, int row) {
        return IntStream.range(0, model.getColumnCount())
                .mapToObj(column -> String.valueOf(model.getValueAt(row, column))).toList();
    }

    @Test
    void theSpreadNeedsBothSides() {
        assertEquals("10.0%", HubPricesTableModel.spread(100.0, 90.0));
        assertEquals("-10.0%", HubPricesTableModel.spread(100.0, 110.0));
        assertEquals("", HubPricesTableModel.spread(null, 90.0));
        assertEquals("", HubPricesTableModel.spread(100.0, null));
        assertEquals("", HubPricesTableModel.spread(0.0, 90.0));
    }

    @Test
    void theCheapestHubAndTheOneThatPaysTheMostAreNamed() {
        List<Row> rows = List.of(row(TradeHub.JITA, 200.0, 150.0), row(TradeHub.AMARR, 180.0, 140.0),
                row(TradeHub.RENS, null, 155.0));

        assertEquals("It is cheapest in Amarr, 180.00 ISK. The buyers pay the most in Rens, 155.00 ISK.",
                HubPricesTableModel.advice(rows));
    }

    @Test
    void whatIsMissingIsTold() {
        assertEquals("Nobody sells it there. Nobody there wants to buy it.",
                HubPricesTableModel.advice(List.of(row(TradeHub.JITA, null, null))));
        assertEquals("It is cheapest in Jita, 5.00 ISK. Nobody there wants to buy it. Couldn't read Hek and Rens - "
                + "see the log.", HubPricesTableModel.advice(List.of(row(TradeHub.JITA, 5.0, null),
                failed(TradeHub.HEK), failed(TradeHub.RENS))));
        assertEquals("Couldn't read the trade hubs - see the log.",
                HubPricesTableModel.advice(List.of(failed(TradeHub.HEK))));
    }
}
