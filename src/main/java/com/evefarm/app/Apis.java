package com.evefarm.app;

import com.evefarm.esi.Adam4EveApi;
import com.evefarm.esi.AssetsApi;
import com.evefarm.esi.AutopilotApi;
import com.evefarm.esi.ClonesApi;
import com.evefarm.esi.ContractsApi;
import com.evefarm.esi.CorporationApi;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.FuzzworkApi;
import com.evefarm.esi.IndustryApi;
import com.evefarm.esi.IndustryIndexApi;
import com.evefarm.esi.JaniceApi;
import com.evefarm.esi.LocationApi;
import com.evefarm.esi.LoyaltyApi;
import com.evefarm.esi.MarketsApi;
import com.evefarm.esi.PlanetsApi;
import com.evefarm.esi.ScoutApi;
import com.evefarm.esi.SkillCatalogApi;
import com.evefarm.esi.SkillsApi;
import com.evefarm.esi.StandingsApi;
import com.evefarm.esi.StarMapApi;
import com.evefarm.esi.StaticData;
import com.evefarm.esi.UniverseApi;
import com.evefarm.esi.WalletApi;

final class Apis {

    final Adam4EveApi adam4Eve;
    final AssetsApi assets;
    final AutopilotApi autopilot;
    final ClonesApi clones;
    final ContractsApi contracts;
    final CorporationApi corporation;
    final FuzzworkApi fuzzwork;
    final IndustryApi industry;
    final IndustryIndexApi industryIndex;
    final JaniceApi janice;
    final LocationApi location;
    final LoyaltyApi loyalty;
    final MarketsApi markets;
    final PlanetsApi planets;
    final ScoutApi scout;
    final SkillCatalogApi skillCatalog;
    final SkillsApi skills;
    final StandingsApi standings;
    final StarMapApi starMap;
    final StaticData staticData;
    final UniverseApi universe;
    final WalletApi wallet;

    Apis() {
        EsiHttpClient esi = new EsiHttpClient();
        assets = new AssetsApi(esi);
        autopilot = new AutopilotApi(esi);
        clones = new ClonesApi(esi);
        contracts = new ContractsApi(esi);
        corporation = new CorporationApi(esi);
        industry = new IndustryApi(esi);
        industryIndex = new IndustryIndexApi(esi);
        location = new LocationApi(esi);
        loyalty = new LoyaltyApi(esi);
        markets = new MarketsApi(esi);
        planets = new PlanetsApi(esi);
        skillCatalog = new SkillCatalogApi(esi);
        skills = new SkillsApi(esi);
        standings = new StandingsApi(esi);
        starMap = new StarMapApi(esi);
        universe = new UniverseApi(esi);
        wallet = new WalletApi(esi);

        adam4Eve = new Adam4EveApi();
        fuzzwork = new FuzzworkApi();
        janice = new JaniceApi();
        scout = new ScoutApi();
        staticData = new StaticData(fuzzwork);
    }
}
