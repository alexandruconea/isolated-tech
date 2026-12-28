package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.PriceCacheDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.TypeCacheDao;
import com.evefarm.esi.FuzzworkApi;
import com.evefarm.esi.JaniceApi;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.dto.FuzzworkAggregateDto;
import com.evefarm.esi.dto.JaniceItemDto;
import com.evefarm.esi.dto.MarketPriceDto;
import com.evefarm.model.PriceMode;
import com.evefarm.model.TypeInfo;
import com.evefarm.util.Platform;
import com.evefarm.util.TokenCipher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.MockedStatic;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PriceServiceTest {

    private final FuzzworkApi fuzzwork = mock(FuzzworkApi.class);
    private final JaniceApi janice = mock(JaniceApi.class);
    private final Database database = new Database(":memory:");
    private SettingsDao settings;

    @BeforeEach
    void setUp() {
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
    }

    @Test
    void providerFailureIsPropagatedAndDoesNotReplaceTheCache() {
        SettingsDao settings = mock(SettingsDao.class);
        TypeCacheDao types = mock(TypeCacheDao.class);
        FuzzworkApi fuzzwork = mock(FuzzworkApi.class);
        PriceCacheDao prices = mock(PriceCacheDao.class);
        when(settings.getOrDefault(SettingsDao.PRICE_PROVIDER, PriceService.PROVIDER_CCP))
                .thenReturn(PriceService.PROVIDER_FUZZWORK);
        when(types.listAllTypeIds()).thenReturn(List.of(34));
        when(fuzzwork.fetchAggregates(List.of(34))).thenThrow(new IllegalStateException("network down"));
        PriceService service = new PriceService(mock(MarketsApi.class), fuzzwork, mock(JaniceApi.class),
                prices, types, settings);

        assertThrows(IllegalStateException.class, service::refreshPrices);

        verify(prices, never()).replaceAllDetailed(ArgumentMatchers.anyMap());
    }

    @Test
    void selectingJaniceWithoutAKeyIsARefreshFailure() {
        SettingsDao settings = mock(SettingsDao.class);
        when(settings.getOrDefault(SettingsDao.PRICE_PROVIDER, PriceService.PROVIDER_CCP))
                .thenReturn(PriceService.PROVIDER_JANICE);
        when(settings.getOrDefault(SettingsDao.JANICE_API_KEY, "")).thenReturn("");
        PriceService service = new PriceService(mock(MarketsApi.class), mock(FuzzworkApi.class),
                mock(JaniceApi.class), mock(PriceCacheDao.class), mock(TypeCacheDao.class), settings);

        assertThrows(IllegalStateException.class, service::refreshPrices);
    }

    @Test
    void aJaniceKeySavedOnTheOtherSystemAsksForTheKeyAgain() {
        SettingsDao settings = mock(SettingsDao.class);
        when(settings.getOrDefault(SettingsDao.PRICE_PROVIDER, PriceService.PROVIDER_CCP))
                .thenReturn(PriceService.PROVIDER_JANICE);
        when(settings.getOrDefault(SettingsDao.JANICE_API_KEY, ""))
                .thenReturn(Platform.isWindows() ? "keyring:AAAA" : "dpapi:AAAA");
        PriceService service = new PriceService(mock(MarketsApi.class), mock(FuzzworkApi.class),
                mock(JaniceApi.class), mock(PriceCacheDao.class), mock(TypeCacheDao.class), settings);

        IllegalStateException error = assertThrows(IllegalStateException.class, service::refreshPrices);

        assertTrue(error.getMessage().contains("enter it again in Options > Settings"), error.getMessage());
    }

    @Test
    void screensKeepWorkingWithSavedPricesWhenTheProviderIsDown() {
        SettingsDao settings = mock(SettingsDao.class);
        FuzzworkApi fuzzwork = mock(FuzzworkApi.class);
        PriceCacheDao prices = mock(PriceCacheDao.class);
        when(settings.getOrDefault(SettingsDao.PRICE_PROVIDER, PriceService.PROVIDER_CCP))
                .thenReturn(PriceService.PROVIDER_FUZZWORK);
        when(prices.findStaleTypeIds(eq(List.of(34, 35)), any())).thenReturn(Set.of(35));
        when(fuzzwork.fetchAggregates(List.of(35))).thenThrow(new IllegalStateException("network down"));
        PriceService service = new PriceService(mock(MarketsApi.class), fuzzwork, mock(JaniceApi.class),
                prices, mock(TypeCacheDao.class), settings);

        assertDoesNotThrow(() -> service.ensureFreshPrices(List.of(34, 35)));

        verify(prices, never()).replaceAllDetailed(ArgumentMatchers.anyMap());
    }

    @Test
    void aProviderThatIsDownIsNotAskedAgainByEveryScreenButAManualUpdateStillTries() {
        SettingsDao settings = mock(SettingsDao.class);
        TypeCacheDao types = mock(TypeCacheDao.class);
        FuzzworkApi fuzzwork = mock(FuzzworkApi.class);
        PriceCacheDao prices = mock(PriceCacheDao.class);
        when(settings.getOrDefault(SettingsDao.PRICE_PROVIDER, PriceService.PROVIDER_CCP))
                .thenReturn(PriceService.PROVIDER_FUZZWORK);
        when(types.listAllTypeIds()).thenReturn(List.of(34, 35));
        when(prices.findStaleTypeIds(any(), any())).thenReturn(Set.of(35));
        when(fuzzwork.fetchAggregates(any())).thenThrow(new IllegalStateException("network down"));
        PriceService service = new PriceService(mock(MarketsApi.class), fuzzwork, mock(JaniceApi.class),
                prices, types, settings);

        service.ensureFreshPrices(List.of(34, 35));
        service.ensureFreshPrices(List.of(34, 35));
        assertThrows(IllegalStateException.class, service::refreshPrices);

        verify(fuzzwork, times(1)).fetchAggregates(List.of(35));
        verify(fuzzwork, times(1)).fetchAggregates(List.of(34, 35));
    }

    @Test
    void anAveragePriceLeftFromCcpIsAskedForAgainAfterChoosingFuzzwork() {
        SettingsDao settings = mock(SettingsDao.class);
        FuzzworkApi fuzzwork = mock(FuzzworkApi.class);
        PriceCacheDao prices = mock(PriceCacheDao.class);
        when(settings.getOrDefault(SettingsDao.PRICE_PROVIDER, PriceService.PROVIDER_CCP))
                .thenReturn(PriceService.PROVIDER_FUZZWORK);
        when(prices.findStaleTypeIds(eq(List.of(34, 35)), any())).thenReturn(Set.of());
        when(prices.findAveragePricedTypeIds()).thenReturn(Set.of(35, 36));
        when(fuzzwork.fetchAggregates(List.of(35))).thenReturn(Map.of());
        PriceService service = new PriceService(mock(MarketsApi.class), fuzzwork, mock(JaniceApi.class),
                prices, mock(TypeCacheDao.class), settings);

        service.ensureFreshPrices(List.of(34, 35));
        service.ensureFreshPrices(List.of(34, 35));

        verify(fuzzwork, times(1)).fetchAggregates(List.of(35));
    }

    @Test
    void anItemTheProviderHasNoPriceForIsNotAskedForAgainWithinAnHour() {
        SettingsDao settings = mock(SettingsDao.class);
        FuzzworkApi fuzzwork = mock(FuzzworkApi.class);
        PriceCacheDao prices = mock(PriceCacheDao.class);
        when(settings.getOrDefault(SettingsDao.PRICE_PROVIDER, PriceService.PROVIDER_CCP))
                .thenReturn(PriceService.PROVIDER_FUZZWORK);
        when(prices.findStaleTypeIds(eq(List.of(34, 99)), any())).thenReturn(Set.of(99));
        when(fuzzwork.fetchAggregates(List.of(99))).thenReturn(Map.of());
        PriceService service = new PriceService(mock(MarketsApi.class), fuzzwork, mock(JaniceApi.class),
                prices, mock(TypeCacheDao.class), settings);

        service.ensureFreshPrices(List.of(34, 99));
        service.ensureFreshPrices(List.of(34, 99));

        verify(fuzzwork, times(1)).fetchAggregates(List.of(99));
    }

    @Test
    void everyPriceFromFuzzworkIsKeptInItsPlace() {
        when(fuzzwork.fetchAggregates(List.of(34))).thenReturn(Map.of(34, new FuzzworkAggregateDto(
                new FuzzworkAggregateDto.Side("4.1", "5.1", "1.1", "3.1", "200", "4.9", "12"),
                new FuzzworkAggregateDto.Side("7.1", "9.1", "6.1", "8.1", "100", "6.5", "11"))));
        PriceService service = savedPrices(PriceService.PROVIDER_FUZZWORK);

        service.refreshPrices();

        Map<PriceMode, Double> read = new EnumMap<>(PriceMode.class);
        for (PriceMode mode : PriceMode.values()) {
            read.put(mode, service.getUnitPrices(mode).get(34));
            assertEquals(read.get(mode), service.getUnitPrice(34, mode).orElseThrow(), mode.toString());
        }
        assertEquals(Map.ofEntries(Map.entry(PriceMode.SELL_MAX, 9.1), Map.entry(PriceMode.SELL_AVG, 7.1),
                Map.entry(PriceMode.SELL_MEDIAN, 8.1), Map.entry(PriceMode.SELL_PERCENTILE, 6.5),
                Map.entry(PriceMode.SELL_MIN, 6.1), Map.entry(PriceMode.MIDPOINT, (6.1 + 5.1) / 2),
                Map.entry(PriceMode.BUY_MAX, 5.1), Map.entry(PriceMode.BUY_AVG, 4.1),
                Map.entry(PriceMode.BUY_MEDIAN, 3.1), Map.entry(PriceMode.BUY_PERCENTILE, 4.9),
                Map.entry(PriceMode.BUY_MIN, 1.1)), read);
        assertEquals(Map.of(34, 100.0), service.getSellVolumes());
    }

    @Test
    void whatFuzzworkLeavesOutOrWritesWrongIsNoPrice() {
        when(fuzzwork.fetchAggregates(List.of(34))).thenReturn(Map.of(34, new FuzzworkAggregateDto(null,
                new FuzzworkAggregateDto.Side("", null, "NaN?", "8.1", null, null, null))));
        PriceService service = savedPrices(PriceService.PROVIDER_FUZZWORK);

        service.refreshPrices();

        assertEquals(Map.of(34, 8.1), service.getUnitPrices(PriceMode.SELL_MEDIAN));
        assertEquals(Map.of(), service.getUnitPrices(PriceMode.SELL_MIN));
        assertEquals(Map.of(), service.getUnitPrices(PriceMode.BUY_MAX));
    }

    @Test
    void thePricesFromJaniceAreAskedForWithTheSavedKey() {
        when(janice.fetchPrices(List.of(34), "key")).thenReturn(Map.of(34, new JaniceItemDto(
                new JaniceItemDto.ItemType(34), new JaniceItemDto.Prices(5.1, 6.1),
                new JaniceItemDto.Prices(4.9, 6.5))));
        PriceService service = savedPrices(PriceService.PROVIDER_JANICE);
        settings.set(SettingsDao.JANICE_API_KEY, "sealed key");

        try (MockedStatic<TokenCipher> cipher = mockStatic(TokenCipher.class)) {
            cipher.when(() -> TokenCipher.decrypt("sealed key")).thenReturn("key");
            service.refreshPrices();
        }

        assertEquals(Map.of(34, 6.1), service.getUnitPrices(PriceMode.SELL_MIN));
        assertEquals(Map.of(34, 6.5), service.getUnitPrices(PriceMode.SELL_PERCENTILE));
        assertEquals(Map.of(34, 5.1), service.getUnitPrices(PriceMode.BUY_MAX));
        assertEquals(Map.of(34, 4.9), service.getUnitPrices(PriceMode.BUY_PERCENTILE));
    }

    @Test
    void theAveragePriceFromEveIsUsedAndTheAdjustedOneWhenThereIsNoOther() {
        MarketsApi markets = mock(MarketsApi.class);
        when(markets.listPrices()).thenReturn(List.of(new MarketPriceDto(34, 4.5, 4.0),
                new MarketPriceDto(35, null, 9.0)));
        PriceService service = new PriceService(markets, fuzzwork, janice, new PriceCacheDao(database),
                new TypeCacheDao(database), settings);

        service.refreshPrices();

        assertEquals(Map.of(34, 4.5, 35, 9.0), service.getUnitPrices());
        assertEquals(4.5, service.getUnitPrice(34).orElseThrow());
        assertTrue(service.getUnitPrice(36).isEmpty());
    }

    @Test
    void anUnknownKindOfPriceInTheSettingsCountsAsTheAverageSellPrice() {
        when(fuzzwork.fetchAggregates(List.of(34))).thenReturn(Map.of(34, new FuzzworkAggregateDto(null,
                new FuzzworkAggregateDto.Side("7.1", "9.1", "6.1", "8.1", "100", "6.5", "11"))));
        PriceService service = savedPrices(PriceService.PROVIDER_FUZZWORK);
        service.refreshPrices();

        settings.set(SettingsDao.DEFAULT_PRICE_MODE, PriceMode.SELL_MIN.name());
        assertEquals(Map.of(34, 6.1), service.getUnitPrices());
        settings.set(SettingsDao.DEFAULT_PRICE_MODE, "SELL_WHATEVER");
        assertEquals(Map.of(34, 7.1), service.getUnitPrices());
    }

    private PriceService savedPrices(String provider) {
        TypeCacheDao types = new TypeCacheDao(database);
        types.upsert(new TypeInfo(34, "Tritanium", "Mineral", "Material", 0.01), 18, 4);
        settings.set(SettingsDao.PRICE_PROVIDER, provider);
        return new PriceService(mock(MarketsApi.class), fuzzwork, janice, new PriceCacheDao(database), types, settings);
    }
}
