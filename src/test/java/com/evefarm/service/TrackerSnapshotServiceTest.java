package com.evefarm.service;

import com.evefarm.auth.AuthService;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.AssetDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.SkillPointFilterDao;
import com.evefarm.db.dao.SnapshotDao;
import com.evefarm.esi.ClonesApi;
import com.evefarm.esi.ContractsApi;
import com.evefarm.esi.IndustryApi;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.SkillsApi;
import com.evefarm.esi.WalletApi;
import com.evefarm.esi.dto.CharacterClonesDto;
import com.evefarm.esi.dto.CharacterSkillsDto;
import com.evefarm.esi.dto.ContractDto;
import com.evefarm.esi.dto.IndustryJobDto;
import com.evefarm.model.IndustryActivity;
import com.evefarm.model.LoyaltyPointRow;
import com.evefarm.model.SkillPointFilter;
import com.evefarm.model.TrackerSnapshot;
import com.evefarm.model.TypeQuantity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrackerSnapshotServiceTest {

    @Test
    void lpIsWorthTheIskPerLpTargetOfTheLpStore() {
        AuthService auth = mock(AuthService.class);
        when(auth.getValidAccessToken(42L)).thenReturn("token");
        LoyaltyPointService loyalty = mock(LoyaltyPointService.class);
        when(loyalty.getLoyaltyPoints(42L)).thenReturn(List.of(
                new LoyaltyPointRow(1000043L, 2_678_483L), new LoyaltyPointRow(1000419L, 53_000L)));
        SettingsDao settings = settings();
        LpTargetSettings targets = new LpTargetSettings(settings);
        settings.set(SettingsDao.LP_STORE_FAVORITE_CORPORATION_ID, "1000043");
        targets.setDefault(700);
        TrackerSnapshotService tracker = tracker(auth, mock(WalletApi.class), mock(AssetDao.class),
                mock(SnapshotDao.class), mock(IndustryApi.class), mock(PriceService.class),
                mock(IndustryCatalogService.class), loyalty, settings);

        TrackerSnapshot snapshot = tracker.captureSnapshot(42L);

        assertEquals(2_678_483 * 700.0, snapshot.lpValue(), "only the favorite corporation's LP, at the target");
        assertEquals(snapshot.lpValue(), snapshot.totalValue());
        verify(loyalty).refreshLoyaltyPointsForCharacter(42L);

        targets.set(1000043L, 950);
        targets.set(1000419L, 2_000);
        assertEquals(2_678_483 * 950.0, tracker.captureSnapshot(42L).lpValue(), "at the target of that corporation");
    }

    @Test
    void aFailedSourcePreventsTheSnapshotFromBeingPersisted() {
        AuthService auth = mock(AuthService.class);
        WalletApi wallet = mock(WalletApi.class);
        SnapshotDao snapshots = mock(SnapshotDao.class);
        when(auth.getValidAccessToken(42L)).thenReturn("token");
        when(wallet.getBalance(42L, "token")).thenThrow(new IllegalStateException("ESI down"));
        TrackerSnapshotService tracker = tracker(auth, wallet, mock(AssetDao.class), snapshots);

        assertThrows(IllegalStateException.class, () -> tracker.captureSnapshot(42L));

        verify(snapshots, never()).insert(any());
    }

    @Test
    void aCompleteSnapshotIsPersistedWithRealValues() {
        AuthService auth = mock(AuthService.class);
        WalletApi wallet = mock(WalletApi.class);
        AssetDao assets = mock(AssetDao.class);
        SnapshotDao snapshots = mock(SnapshotDao.class);
        when(auth.getValidAccessToken(42L)).thenReturn("token");
        when(wallet.getBalance(42L, "token")).thenReturn(100.0);
        when(assets.sumTotalValue(42L)).thenReturn(200.0);
        TrackerSnapshotService tracker = tracker(auth, wallet, assets, snapshots);

        TrackerSnapshot snapshot = tracker.captureSnapshot(42L);

        assertEquals(300.0, snapshot.totalValue());
        verify(snapshots).insert(snapshot);
    }

    @Test
    void runningJobsCountEveryUnitTheirRunsMake() {
        AuthService auth = mock(AuthService.class);
        WalletApi wallet = mock(WalletApi.class);
        IndustryApi industry = mock(IndustryApi.class);
        PriceService prices = mock(PriceService.class);
        IndustryCatalogService catalog = mock(IndustryCatalogService.class);
        when(catalog.unitsPerRun(anyInt(), anyInt())).thenCallRealMethod();
        when(auth.getValidAccessToken(42L)).thenReturn("token");
        when(industry.listActiveJobs(42L, "token")).thenReturn(List.of(
                job(9, 46166, 16672, 2),
                job(1, 1000, 2000, 3)));
        when(catalog.activity(46166, IndustryActivity.REACTION)).thenReturn(Optional.of(new IndustryActivity(46166,
                IndustryActivity.REACTION, 10800, List.of(), List.of(new TypeQuantity(16672, 200)), Map.of(),
                List.of())));
        when(catalog.activity(1000, IndustryActivity.MANUFACTURING)).thenReturn(Optional.empty());
        when(prices.getUnitPrice(16672)).thenReturn(OptionalDouble.of(10.0));
        when(prices.getUnitPrice(2000)).thenReturn(OptionalDouble.of(5.0));
        TrackerSnapshotService tracker = tracker(auth, wallet, mock(AssetDao.class), mock(SnapshotDao.class),
                industry, prices, catalog);

        TrackerSnapshot snapshot = tracker.captureSnapshot(42L);

        assertEquals(2 * 200 * 10.0 + 3 * 5.0, snapshot.manufacturingValue(), 1e-9);
    }

    @Test
    void implantsInEveryCloneCountNotOnlyTheActiveOne() {
        AuthService auth = mock(AuthService.class);
        ClonesApi clones = mock(ClonesApi.class);
        PriceService prices = mock(PriceService.class);
        when(auth.getValidAccessToken(42L)).thenReturn("token");
        when(clones.listImplants(42L, "token")).thenReturn(List.of(10209, 10217));
        when(clones.getClones(42L, "token")).thenReturn(new CharacterClonesDto(null, null, List.of(
                new CharacterClonesDto.JumpClone(1, null, null, List.of(33516, 25868)),
                new CharacterClonesDto.JumpClone(2, null, null, List.of()))));
        when(prices.getUnitPrice(10209)).thenReturn(OptionalDouble.of(100.0));
        when(prices.getUnitPrice(10217)).thenReturn(OptionalDouble.of(200.0));
        when(prices.getUnitPrice(33516)).thenReturn(OptionalDouble.of(1_000.0));
        when(prices.getUnitPrice(25868)).thenReturn(OptionalDouble.of(5_000.0));
        TrackerSnapshotService tracker = tracker(auth, mock(WalletApi.class), mock(AssetDao.class),
                mock(SnapshotDao.class), mock(IndustryApi.class), prices, mock(IndustryCatalogService.class),
                mock(LoyaltyPointService.class), settings(), clones);

        TrackerSnapshot snapshot = tracker.captureSnapshot(42L);

        assertEquals(6_300.0, snapshot.implantsValue(), 1e-9, "the active clone and every jump clone");
    }

    @Test
    void skillPointsAreWorthNothingWithoutBothPricesAndNeverLessThanNothing() {
        assertEquals(10 * 270.0, skillPointValue(OptionalDouble.of(730), OptionalDouble.of(460)), 1e-9);
        assertEquals(0, skillPointValue(OptionalDouble.empty(), OptionalDouble.of(460)));
        assertEquals(0, skillPointValue(OptionalDouble.of(730), OptionalDouble.empty()));
        assertEquals(0, skillPointValue(OptionalDouble.of(400), OptionalDouble.of(460)));
    }

    private static double skillPointValue(OptionalDouble injector, OptionalDouble extractor) {
        AuthService auth = mock(AuthService.class);
        PriceService prices = mock(PriceService.class);
        SkillsApi skills = mock(SkillsApi.class);
        SkillPointFilterDao filters = mock(SkillPointFilterDao.class);
        ClonesApi clones = mock(ClonesApi.class);
        SettingsDao settings = settings();
        when(auth.getValidAccessToken(42L)).thenReturn("token");
        when(clones.getClones(42L, "token")).thenReturn(new CharacterClonesDto(null, null, List.of()));
        when(skills.getSkills(42L, "token")).thenReturn(new CharacterSkillsDto(10_000_000, null, List.of()));
        when(filters.find(42L)).thenReturn(new SkillPointFilter(true, 0));
        when(prices.getUnitPrice(40520)).thenReturn(injector);
        when(prices.getUnitPrice(40519)).thenReturn(extractor);
        return new TrackerSnapshotService(auth, mock(WalletApi.class), clones, mock(MarketsApi.class),
                mock(ContractsApi.class), mock(IndustryApi.class), skills, mock(LoyaltyPointService.class), prices,
                mock(AssetDao.class), mock(SnapshotDao.class), filters, settings, new LpTargetSettings(settings),
                mock(IndustryCatalogService.class)).captureSnapshot(42L).skillPointValue();
    }

    @Test
    void onlyTheCharactersOwnOpenContractsCount() {
        List<ContractDto> contracts = List.of(
                contract("item_exchange", "outstanding", 42, null, false, 100, 0, 0),
                contract("item_exchange", "outstanding", 7, null, false, 500, 0, 0),
                contract("courier", "outstanding", 42, null, false, 0, 10, 1000),
                contract("courier", "in_progress", 7, 42, false, 0, 50, 2000),
                contract("item_exchange", "outstanding", 42, null, true, 300, 0, 0),
                contract("item_exchange", "finished", 42, 7, false, 900, 0, 0));

        assertEquals(110, TrackerSnapshotService.contractsValue(contracts, 42), 1e-9);
        assertEquals(3000, TrackerSnapshotService.contractCollateralValue(contracts, 42), 1e-9);
    }

    private static SettingsDao settings() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        return new SettingsDao(database);
    }

    private static IndustryJobDto job(int activityId, int blueprintTypeId, int productTypeId, int runs) {
        return new IndustryJobDto(activityId * 1000L + blueprintTypeId, activityId, null, "active", blueprintTypeId,
                productTypeId, runs, null, null, null, null, null);
    }

    private static ContractDto contract(String type, String status, Integer issuerId, Integer acceptorId,
                                        boolean forCorporation, double price, double reward, double collateral) {
        return new ContractDto(1, type, status, "", collateral, price, reward, 0.0, null, null, null,
                forCorporation, issuerId, 42, acceptorId, null, null, null);
    }

    private static TrackerSnapshotService tracker(AuthService auth, WalletApi wallet, AssetDao assets,
                                                   SnapshotDao snapshots) {
        return tracker(auth, wallet, assets, snapshots, mock(IndustryApi.class), mock(PriceService.class),
                mock(IndustryCatalogService.class));
    }

    private static TrackerSnapshotService tracker(AuthService auth, WalletApi wallet, AssetDao assets,
                                                   SnapshotDao snapshots, IndustryApi industry, PriceService prices,
                                                   IndustryCatalogService catalog) {
        return tracker(auth, wallet, assets, snapshots, industry, prices, catalog, mock(LoyaltyPointService.class),
                settings());
    }

    private static TrackerSnapshotService tracker(AuthService auth, WalletApi wallet, AssetDao assets,
                                                   SnapshotDao snapshots, IndustryApi industry, PriceService prices,
                                                   IndustryCatalogService catalog, LoyaltyPointService loyalty,
                                                   SettingsDao settings) {
        ClonesApi clones = mock(ClonesApi.class);
        when(clones.listImplants(42L, "token")).thenReturn(List.of());
        when(clones.getClones(42L, "token")).thenReturn(new CharacterClonesDto(null, null, List.of()));
        return tracker(auth, wallet, assets, snapshots, industry, prices, catalog, loyalty, settings, clones);
    }

    private static TrackerSnapshotService tracker(AuthService auth, WalletApi wallet, AssetDao assets,
                                                   SnapshotDao snapshots, IndustryApi industry, PriceService prices,
                                                   IndustryCatalogService catalog, LoyaltyPointService loyalty,
                                                   SettingsDao settings, ClonesApi clones) {
        MarketsApi markets = mock(MarketsApi.class);
        ContractsApi contracts = mock(ContractsApi.class);
        SkillsApi skills = mock(SkillsApi.class);
        SkillPointFilterDao filters = mock(SkillPointFilterDao.class);
        when(markets.listCharacterOrders(42L, "token")).thenReturn(List.of());
        when(contracts.listContracts(42L, "token")).thenReturn(List.of());
        when(skills.getSkills(42L, "token")).thenReturn(new CharacterSkillsDto(0, null, List.of()));
        when(filters.find(42L)).thenReturn(new SkillPointFilter(false, 0));
        return new TrackerSnapshotService(auth, wallet, clones, markets, contracts, industry, skills, loyalty, prices,
                assets, snapshots, filters, settings, new LpTargetSettings(settings), catalog);
    }
}
