package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.model.BlueprintChoice;
import com.evefarm.service.BuildPlanner;
import com.evefarm.service.BuildRankingService;
import com.evefarm.service.BuildRankingService.Ranked;
import com.evefarm.service.BuildRankingService.Source;
import com.evefarm.service.IndustryCalculator.Structure;
import com.evefarm.service.IndustryService;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

class WhatToBuildPanelTest {

    private static final IndustryService.Settings SETTINGS = new IndustryService.Settings(0, null, 1, 0, 0, false,
            "Jita", Structure.RAITARU, List.of(), Structure.ATHANOR, List.of(), 0, null, BuildPlanner.Mode.ALL, 10, 20,
            Map.of(), BuildPlanner.Surplus.KEEP, IndustryService.Stock.NONE);
    private static final Ranked RIFTER = new Ranked(new BlueprintChoice(691, "Rifter", "Frigate", "Ship", "Tech I"),
            null, Source.RESEARCHED, 10, 20, 587, "Rifter", 1, 400_000, -50_000, 100_000, Duration.ofHours(1), true,
            null);

    private final CountDownLatch rankingEnds = new CountDownLatch(1);
    private WhatToBuildPanel panel;

    @BeforeEach
    void startRanking() throws Exception {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        try (MockedConstruction<EsiHttpClient> ignored = mockConstruction(EsiHttpClient.class);
             MockedConstruction<BuildRankingService> ignoredRanking = mockConstruction(BuildRankingService.class,
                     (service, context) -> when(service.rank(any(), anyBoolean(), any())).thenAnswer(call -> {
                         rankingEnds.await();
                         return List.of(RIFTER);
                     }))) {
            AppContext context = new AppContext(database);
            SwingUtilities.invokeAndWait(() -> {
                panel = new WhatToBuildPanel(context.tableServices, context.settingsDao, context.buildRankingService,
                        context.characterService, () -> SETTINGS, row -> {
                });
                panel.onShown();
            });
        }
    }

    private int rows() {
        return Parts.all(panel, JTable.class).getFirst().getRowCount();
    }

    private void untilTheRankingEnds() throws Exception {
        rankingEnds.countDown();
        Parts.until(() -> Parts.button(panel, "Rank Again").isEnabled(), () -> Parts.texts(panel));
    }

    @Test
    void theRankingIsShownWhenItEnds() throws Exception {
        untilTheRankingEnds();

        Parts.until(() -> rows() == 1, () -> Parts.texts(panel));
        assertTrue(Parts.texts(panel).stream().anyMatch(text -> text.startsWith("1 blueprint of yours")),
                () -> Parts.texts(panel).toString());
    }

    @Test
    void aRankingOfTheCharactersFromBeforeIsNotShown() throws Exception {
        SwingUtilities.invokeAndWait(panel::refreshCharacterFilter);

        untilTheRankingEnds();

        assertTrue(Parts.texts(panel).contains("Your characters changed - click Rank Again to rank with the new ones."),
                () -> Parts.texts(panel).toString());
        assertEquals(0, rows());
    }
}
