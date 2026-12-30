package com.evefarm.app;

import com.evefarm.auth.AuthService;
import com.evefarm.db.Database;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.service.AbyssLootService;
import com.evefarm.service.AbyssRunService;
import com.evefarm.service.AbyssTrackerService;
import com.evefarm.service.AgentImportService;
import com.evefarm.service.AgentService;
import com.evefarm.service.AggroWatchService;
import com.evefarm.service.AlertService;
import com.evefarm.service.AssetService;
import com.evefarm.service.AutopilotService;
import com.evefarm.service.BackupRestoreService;
import com.evefarm.service.BeltKillMilestoneService;
import com.evefarm.service.BlueprintService;
import com.evefarm.service.BuildRankingService;
import com.evefarm.service.CelestialNameService;
import com.evefarm.service.CharacterLocationService;
import com.evefarm.service.CharacterService;
import com.evefarm.service.CloneService;
import com.evefarm.service.ContractService;
import com.evefarm.service.CorporationService;
import com.evefarm.service.CorporationTracker;
import com.evefarm.service.EntityNameCacheService;
import com.evefarm.service.EveSettingsService;
import com.evefarm.service.ForecastSettings;
import com.evefarm.service.GasReactionService;
import com.evefarm.service.IncomeSources;
import com.evefarm.service.IndustryCatalogService;
import com.evefarm.service.IndustryJobService;
import com.evefarm.service.IndustryMarketService;
import com.evefarm.service.IndustryService;
import com.evefarm.service.IntelService;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.JournalService;
import com.evefarm.service.JumpCounter;
import com.evefarm.service.JumpService;
import com.evefarm.service.KillService;
import com.evefarm.service.KillsReportService;
import com.evefarm.service.LocationNameCacheService;
import com.evefarm.service.LoyaltyPointService;
import com.evefarm.service.LpOfferDepthService;
import com.evefarm.service.LpOfferPricingService;
import com.evefarm.service.LpPurchaseService;
import com.evefarm.service.LpTargetSettings;
import com.evefarm.service.MarketHistoryService;
import com.evefarm.service.MarketOrderService;
import com.evefarm.service.MarketPriceService;
import com.evefarm.service.MarketQuoteService;
import com.evefarm.service.MarketTreeService;
import com.evefarm.service.MarketWatchService;
import com.evefarm.service.MiningService;
import com.evefarm.service.NotificationService;
import com.evefarm.service.NpcCatalogService;
import com.evefarm.service.OfficerService;
import com.evefarm.service.OrderBookService;
import com.evefarm.service.OreCatalogService;
import com.evefarm.service.PlaceNameService;
import com.evefarm.service.PlanetCatalogService;
import com.evefarm.service.PlanetPlanService;
import com.evefarm.service.PlanetTemplateFolder;
import com.evefarm.service.PlanetTemplateService;
import com.evefarm.service.PlanetaryService;
import com.evefarm.service.PriceHistoryService;
import com.evefarm.service.PriceListService;
import com.evefarm.service.PriceService;
import com.evefarm.service.RefiningService;
import com.evefarm.service.RegionOrders;
import com.evefarm.service.SavedFilterService;
import com.evefarm.service.SchedulerService;
import com.evefarm.service.SellingFeesService;
import com.evefarm.service.SkillCatalogService;
import com.evefarm.service.SkillService;
import com.evefarm.service.StandingService;
import com.evefarm.service.StarMapLiveService;
import com.evefarm.service.StarMapService;
import com.evefarm.service.StructureNames;
import com.evefarm.service.TableServices;
import com.evefarm.service.TrackerCombinationService;
import com.evefarm.service.TrackerHistoryService;
import com.evefarm.service.TrackerSnapshotService;
import com.evefarm.service.TradeHubService;
import com.evefarm.service.TransactionService;
import com.evefarm.service.TypeNameCacheService;
import com.evefarm.service.ValueSummaryService;
import com.evefarm.service.VoiceService;
import com.evefarm.service.WormholeService;
import com.evefarm.update.UpdateInstaller;
import com.evefarm.update.UpdateService;
import com.evefarm.util.AppPaths;

import java.time.Clock;

public final class AppContext {

    public final SettingsDao settingsDao;
    public final TableColumnStateDao tableColumnStateDao;
    public final SavedFilterService savedFilterService;
    public final LpTargetSettings lpTargetSettings;
    public final ForecastSettings forecastSettings;

    public final AuthService authService;
    public final CharacterService characterService;
    public final EveSettingsService eveSettingsService;

    public final TypeNameCacheService typeNameCacheService;
    public final LocationNameCacheService locationNameCacheService;
    public final PlaceNameService placeNameService;
    public final EntityNameCacheService entityNameCacheService;
    public final ItemIconService itemIconService;
    public final TableServices tableServices;

    public final NpcCatalogService npcCatalogService;
    public final IndustryCatalogService industryCatalogService;
    public final OreCatalogService oreCatalogService;
    public final MarketTreeService marketTreeService;
    public final SkillCatalogService skillCatalogService;
    public final StarMapService starMapService;

    public final PriceService priceService;
    public final PriceHistoryService priceHistoryService;
    public final MarketPriceService marketPriceService;
    public final MarketHistoryService marketHistoryService;
    public final TradeHubService tradeHubService;
    public final PriceListService priceListService;

    public final StarMapLiveService starMapLiveService;
    public final WormholeService wormholeService;
    public final JumpService jumpService;
    public final CharacterLocationService characterLocationService;
    public final AutopilotService autopilotService;

    public final CloneService cloneService;
    public final SkillService skillService;
    public final StandingService standingService;
    public final SellingFeesService sellingFeesService;

    public final AssetService assetService;
    public final JournalService journalService;
    public final TransactionService transactionService;
    public final MarketWatchService marketWatchService;
    public final MarketOrderService marketOrderService;
    public final OrderBookService orderBookService;
    public final ContractService contractService;

    public final KillService killService;
    public final BeltKillMilestoneService beltKillMilestoneService;
    public final OfficerService officerService;
    public final KillsReportService killsReportService;
    public final AgentService agentService;
    public final AgentImportService agentImportService;

    public final AbyssRunService abyssRunService;
    public final AbyssLootService abyssLootService;
    public final AbyssTrackerService abyssTrackerService;

    public final AggroWatchService aggroWatchService;
    public final VoiceService voiceService;
    public final IntelService intelService;
    public final AlertService alertService;

    public final LoyaltyPointService loyaltyPointService;
    public final LpOfferPricingService lpOfferPricingService;
    public final LpOfferDepthService lpOfferDepthService;
    public final LpPurchaseService lpPurchaseService;

    public final MiningService miningService;
    public final RefiningService refiningService;

    public final PlanetaryService planetaryService;
    public final PlanetPlanService planetPlanService;
    public final PlanetTemplateService planetTemplateService;

    public final CorporationService corporationService;
    public final CorporationTracker corporationTracker;

    public final IndustryJobService industryJobService;
    public final BlueprintService blueprintService;
    public final IndustryService industryService;
    public final GasReactionService gasReactionService;
    public final BuildRankingService buildRankingService;

    public final TrackerSnapshotService trackerSnapshotService;
    public final TrackerHistoryService trackerHistoryService;
    public final TrackerCombinationService trackerCombinationService;
    public final ValueSummaryService valueSummaryService;

    public final BackupRestoreService backupRestoreService;
    public final UpdateService updateService;
    public final UpdateInstaller updateInstaller;
    public final NotificationService notificationService;
    public final SchedulerService schedulerService;

    public AppContext(Database database) {
        Daos daos = new Daos(database);
        Apis apis = new Apis();
        this.settingsDao = daos.settings;
        this.tableColumnStateDao = daos.tableColumnState;
        this.savedFilterService = new SavedFilterService(daos.savedFilter);
        this.lpTargetSettings = new LpTargetSettings(settingsDao);
        this.forecastSettings = new ForecastSettings(settingsDao);

        this.authService = new AuthService(daos.character, daos.token);
        this.characterService = new CharacterService(authService, daos.character, settingsDao);
        this.eveSettingsService = new EveSettingsService(settingsDao);

        this.typeNameCacheService = new TypeNameCacheService(apis.sde, daos.typeCache);
        this.locationNameCacheService = new LocationNameCacheService(apis.universe, apis.sde, daos.locationCache);
        CelestialNameService celestialNameService = new CelestialNameService(apis.sde);
        this.placeNameService = new PlaceNameService(authService, locationNameCacheService, daos.locationCache,
                daos.walletJournal, apis.universe, apis.adam4Eve);
        this.entityNameCacheService = new EntityNameCacheService(apis.universe, daos.entityNameCache);
        this.itemIconService = new ItemIconService(AppPaths.iconCacheDir());
        this.tableServices = new TableServices(tableColumnStateDao, savedFilterService, itemIconService);

        this.npcCatalogService = new NpcCatalogService(apis.staticData, daos.npcType, daos.itemType, settingsDao,
                daos.kill);
        this.industryCatalogService = new IndustryCatalogService(apis.staticData, apis.sde, daos.industryCatalog,
                settingsDao);
        this.oreCatalogService = new OreCatalogService(apis.staticData, daos.ore, settingsDao);
        this.marketTreeService = new MarketTreeService(apis.staticData, daos.marketTree, settingsDao);
        this.skillCatalogService = new SkillCatalogService(apis.sde, apis.universe, daos.skillCatalog,
                daos.implantBonus, daos.accelerator, settingsDao);
        PlanetCatalogService planetCatalogService = new PlanetCatalogService(apis.staticData, daos.planetCatalog,
                settingsDao);
        this.starMapService = new StarMapService(apis.staticData, daos.starMap, settingsDao);
        JumpCounter jumpCounter = new JumpCounter(starMapService::savedOrDownloaded);

        this.priceService = new PriceService(apis.markets, apis.fuzzwork, apis.janice, daos.priceCache,
                daos.typeCache, settingsDao);
        this.priceHistoryService = new PriceHistoryService(apis.markets, daos.priceHistory);
        this.marketPriceService = new MarketPriceService(new MarketQuoteService(apis.fuzzwork, daos.marketQuote),
                priceHistoryService);
        this.marketHistoryService = new MarketHistoryService(apis.markets, daos.dailyVolume, marketTreeService);
        RegionOrders regionOrders = new RegionOrders(apis.markets);
        this.tradeHubService = new TradeHubService(regionOrders, marketHistoryService, jumpCounter);
        this.priceListService = new PriceListService(settingsDao, daos.itemType, typeNameCacheService,
                npcCatalogService, oreCatalogService, planetCatalogService);

        this.starMapLiveService = new StarMapLiveService(apis.starMap, entityNameCacheService);
        this.wormholeService = new WormholeService(apis.scout);
        this.jumpService = new JumpService(apis.sde, daos.jumpShip, settingsDao, characterService,
                daos.characterSkill, priceService);
        this.characterLocationService = new CharacterLocationService(authService, characterService, apis.location);
        this.autopilotService = new AutopilotService(authService, daos.character, apis.autopilot);

        this.cloneService = new CloneService(apis.clones, daos.characterClone, daos.characterSkill,
                skillCatalogService, apis.sde, locationNameCacheService, daos.locationCache,
                typeNameCacheService, priceService);
        this.skillService = new SkillService(authService, daos.character, apis.skills, apis.clones,
                skillCatalogService, daos.characterSkill, daos.skillPlan, daos.accelerator, cloneService);
        this.standingService = new StandingService(authService, daos.character, apis.standings,
                entityNameCacheService, daos.standing);
        this.sellingFeesService = new SellingFeesService(characterService, skillService, standingService);

        this.assetService = new AssetService(authService, apis.assets, typeNameCacheService,
                locationNameCacheService, priceService, daos.asset);
        this.journalService = new JournalService(authService, apis.wallet, entityNameCacheService,
                daos.walletJournal);
        this.transactionService = new TransactionService(authService, apis.wallet, typeNameCacheService,
                locationNameCacheService, entityNameCacheService, daos.walletTransaction);
        this.marketWatchService = new MarketWatchService(authService, apis.markets, daos.orderCompetition,
                daos.marketOrder);
        this.marketOrderService = new MarketOrderService(authService, apis.markets, typeNameCacheService,
                locationNameCacheService, daos.marketOrder, priceService, marketWatchService, daos.walletJournal);
        this.orderBookService = new OrderBookService(regionOrders, starMapService::savedOrDownloaded, jumpCounter,
                new StructureNames(authService, characterService, locationNameCacheService, daos.locationCache),
                daos.marketOrder);
        this.contractService = new ContractService(authService, apis.contracts, entityNameCacheService,
                locationNameCacheService, daos.contract, typeNameCacheService, priceService);

        this.killService = new KillService(settingsDao, daos.character, daos.kill, daos.encounter,
                npcCatalogService);
        this.beltKillMilestoneService = new BeltKillMilestoneService(daos.kill, settingsDao, npcCatalogService);
        this.officerService = new OfficerService(daos.encounter, daos.officer, daos.walletJournal, daos.itemType,
                npcCatalogService, priceService, apis.universe, celestialNameService);
        this.killsReportService = new KillsReportService();
        this.agentService = new AgentService(daos.agent);
        this.agentImportService = new AgentImportService(apis.staticData, daos.agent, settingsDao);

        this.abyssRunService = new AbyssRunService(daos.abyssalRun, settingsDao);
        this.abyssLootService = new AbyssLootService(daos.itemType, priceService, daos.abyssalRun);
        this.abyssTrackerService = new AbyssTrackerService(authService, apis.location, typeNameCacheService,
                abyssLootService, daos.abyssalRun);

        this.aggroWatchService = new AggroWatchService(killService, daos.character);
        this.voiceService = new VoiceService();
        this.intelService = new IntelService(killService, daos.character, settingsDao, starMapService,
                industryCatalogService, daos.abyssalRun);
        this.alertService = new AlertService(aggroWatchService, settingsDao, voiceService, intelService);

        this.loyaltyPointService = new LoyaltyPointService(authService, apis.loyalty, entityNameCacheService,
                daos.loyaltyPoint);
        this.lpOfferPricingService = new LpOfferPricingService(apis.loyalty, apis.fuzzwork, industryCatalogService,
                typeNameCacheService, priceService, marketHistoryService);
        this.lpOfferDepthService = new LpOfferDepthService(apis.markets, jumpCounter);
        this.lpPurchaseService = new LpPurchaseService(daos.lpPurchase, daos.walletJournal, daos.walletTransaction,
                daos.marketOrder, daos.asset, priceService, marketHistoryService, sellingFeesService,
                lpTargetSettings, lpOfferPricingService, loyaltyPointService, characterService,
                typeNameCacheService);

        this.miningService = new MiningService(authService, daos.character, apis.industry, typeNameCacheService,
                locationNameCacheService, daos.miningLedger, oreCatalogService, priceService);
        this.refiningService = new RefiningService(settingsDao, characterService, daos.characterSkill,
                daos.characterClone);

        this.planetaryService = new PlanetaryService(authService, daos.character, apis.planets,
                celestialNameService, daos.planetColony, planetCatalogService, locationNameCacheService,
                priceService);
        this.planetPlanService = new PlanetPlanService(settingsDao, characterService, daos.characterSkill,
                planetaryService, planetCatalogService, starMapService);
        this.planetTemplateService = new PlanetTemplateService(new PlanetTemplateFolder(settingsDao),
                planetPlanService);

        this.corporationService = new CorporationService(authService, apis.corporation, daos.corporation,
                daos.corporationMarket, daos.corporationIndustry, assetService, transactionService,
                entityNameCacheService, typeNameCacheService, locationNameCacheService, Clock.systemDefaultZone());
        this.corporationTracker = new CorporationTracker(daos.corporation, daos.corporationMarket,
                daos.corporationIndustry, daos.corporationSnapshot, industryCatalogService, priceService,
                Clock.systemDefaultZone());

        this.industryJobService = new IndustryJobService(authService, apis.industry, typeNameCacheService,
                locationNameCacheService, daos.industryJob);
        this.blueprintService = new BlueprintService(authService, daos.character, apis.industry,
                typeNameCacheService, daos.blueprint);
        IndustryMarketService industryMarketService = new IndustryMarketService(apis.industryIndex, apis.markets);
        this.industryService = new IndustryService(industryCatalogService, industryMarketService, priceService,
                skillService, assetService, sellingFeesService);
        this.gasReactionService = new GasReactionService(industryCatalogService, industryMarketService, settingsDao);
        this.buildRankingService = new BuildRankingService(industryService, industryCatalogService,
                blueprintService, corporationService, marketHistoryService, priceService);

        IncomeSources incomeSources = new IncomeSources(daos.walletJournal, daos.walletTransaction,
                daos.industryJob, industryCatalogService, priceService, miningService, loyaltyPointService,
                daos.abyssalRun, daos.lpPurchase, npcCatalogService, settingsDao, lpTargetSettings,
                Clock.systemDefaultZone());
        this.trackerSnapshotService = new TrackerSnapshotService(authService, apis.wallet, apis.clones,
                apis.markets, apis.contracts, apis.industry, apis.skills, loyaltyPointService, priceService,
                daos.asset, daos.snapshot, daos.skillPointFilter, settingsDao, lpTargetSettings,
                industryCatalogService);
        this.trackerHistoryService = new TrackerHistoryService(daos.snapshot, corporationTracker,
                daos.skillPointFilter);
        this.trackerCombinationService = new TrackerCombinationService(daos.snapshot, daos.walletJournal,
                incomeSources, settingsDao, corporationTracker, Clock.systemDefaultZone());
        this.valueSummaryService = new ValueSummaryService(daos.snapshot, daos.asset, characterService,
                daos.walletJournal, daos.loyaltyPoint, npcCatalogService, lpTargetSettings,
                Clock.systemDefaultZone());

        this.backupRestoreService = new BackupRestoreService(database, settingsDao, killService::gameLogDirectory);
        this.updateService = new UpdateService(settingsDao);
        this.updateInstaller = new UpdateInstaller(backupRestoreService);
        this.notificationService = new NotificationService(authService, characterService, industryJobService,
                marketWatchService, apis.skills, apis.contracts, typeNameCacheService, daos.notification,
                settingsDao, lpPurchaseService, planetaryService);
        this.schedulerService = new SchedulerService(authService, characterService, priceService, assetService,
                trackerSnapshotService, daos.updateCooldown, backupRestoreService, killService, skillService,
                notificationService, loyaltyPointService, corporationService, corporationTracker,
                placeNameService);
    }
}
