package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.MarketPriceService;
import com.evefarm.service.PriceHistoryService;
import com.evefarm.service.PriceHistoryService.Histories;
import com.evefarm.service.PriceListService.Item;
import com.evefarm.service.SavedFilterService;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PriceDetailsTest {

    @Test
    void aSkinHasAnIconInTheTitle() {
        SettingsDao settings = mock(SettingsDao.class);
        when(settings.getEnum(any(), any())).thenReturn(Optional.empty());
        when(settings.getOrDefault(any(), any())).thenReturn("");
        Histories nothing = new Histories(List.of(), Map.of(), Set.of());
        PriceHistoryService histories = mock(PriceHistoryService.class);
        when(histories.saved(anyLong(), any(), any())).thenReturn(nothing);
        when(histories.read(anyLong(), any(), any(), any())).thenReturn(nothing);
        MarketPriceService prices = mock(MarketPriceService.class);
        when(prices.prices(any(MarketPlace.class), any(), any())).thenReturn(MarketPriceService.Prices.NONE);
        Item skin = new Item(44219, "Astero Blood Raiders SKIN", 0.01);

        JLabel title = inTheWindow(() -> {
            PriceDetails details = new PriceDetails(new TableServices(mock(TableColumnStateDao.class),
                    mock(SavedFilterService.class), mock(ItemIconService.class)), settings, histories, prices,
                    typeId -> {
                    });
            details.show(skin, MarketPlace.region(10_000_002, "The Forge"), false, false);
            return Parts.all(details, JLabel.class).stream().filter(label -> skin.name().equals(label.getText()))
                    .findFirst().orElseThrow();
        });

        assertEquals(32, title.getIcon().getIconWidth());
    }
}
