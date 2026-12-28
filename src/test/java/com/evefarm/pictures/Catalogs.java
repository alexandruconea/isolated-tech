package com.evefarm.pictures;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;

import java.util.List;

final class Catalogs {

    public static void main(String[] arguments) {
        Workshop.work(Catalogs::everything);
    }

    private static void everything() {
        Database database = new Database();
        MigrationRunner.run(database);
        AppContext app = new AppContext(database);
        List<Runnable> imports = List.of(app.npcCatalogService::refreshIfStale, app.oreCatalogService::refreshIfStale,
                app.industryCatalogService::refreshIfStale, app.skillCatalogService::refreshIfStale,
                app.skillCatalogService::accelerators, app.starMapService::refreshIfStale,
                app.marketTreeService::refreshIfStale, app.jumpService::refreshIfStale,
                app.agentImportService::importAgents, app.planetPlanService::situation);
        imports.forEach(Runnable::run);
    }

    private Catalogs() {
    }
}
