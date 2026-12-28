package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.auth.AuthService;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.esi.EsiException;
import com.evefarm.service.AssetService;
import com.evefarm.service.BlueprintService;
import com.evefarm.service.ContractService;
import com.evefarm.service.CorporationService;
import com.evefarm.service.CorporationTracker;
import com.evefarm.service.IndustryJobService;
import com.evefarm.service.JournalService;
import com.evefarm.service.KillService;
import com.evefarm.service.LoyaltyPointService;
import com.evefarm.service.MarketOrderService;
import com.evefarm.service.MiningService;
import com.evefarm.service.PlaceNameService;
import com.evefarm.service.PlanetaryService;
import com.evefarm.service.PriceService;
import com.evefarm.service.SkillService;
import com.evefarm.service.StandingService;
import com.evefarm.service.TrackerSnapshotService;
import com.evefarm.service.TransactionService;
import com.evefarm.ui.DataUpdater.Category;
import com.evefarm.ui.DataUpdater.Result;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedConstruction;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.nio.channels.ClosedChannelException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DataUpdaterTest {

    private static final Instant NOW = Instant.parse("2026-10-12T12:00:00Z");
    private static final Category ASSETS = category("assets", "Assets", Duration.ofHours(1));
    private static final Category JOURNAL = category("journal", "Journal", Duration.ofHours(1));
    private static final Category SKILLS = category("skills", "Skills", Duration.ofMinutes(5));
    private static final List<Category> CATEGORIES = List.of(ASSETS, JOURNAL, SKILLS);
    private static final long PILOT = 1L;
    private static final long ALT = 2L;
    private static final List<Class<?>> SERVICES = List.of(
            AssetService.class, AuthService.class, BlueprintService.class, ContractService.class,
            CorporationService.class, CorporationTracker.class, IndustryJobService.class,
            JournalService.class, KillService.class, LoyaltyPointService.class, MarketOrderService.class,
            MiningService.class, PlaceNameService.class, PlanetaryService.class, PriceService.class,
            SkillService.class, StandingService.class, TrackerSnapshotService.class,
            TransactionService.class);

    private final List<Result> results = new CopyOnWriteArrayList<>();
    private AppContext context;
    private DataUpdater updater;

    private static Category category(String key, String label, Duration cooldown) {
        return new Category(key, label, cooldown, true, (characters, failures) -> {
        });
    }

    @Test
    void aFailureIsDescribedWithItsRootCause() {
        IllegalStateException error = new IllegalStateException("Failed to refresh journal",
                new IllegalStateException("No stored token for character 2124165849"));

        assertEquals("Failed to refresh journal (No stored token for character 2124165849)",
                DataUpdater.describe(error));
    }

    @Test
    void eveBeingDownIsSaidPlainly() {
        String description = DataUpdater.describe(new IllegalStateException("Failed to refresh assets",
                new EsiException(504, "{\"error\":\"Timeout contacting tranquility\",\"timeout\":10}")));

        assertEquals("EVE's servers didn't answer (HTTP 504). Around 11:00 EVE time that's the daily downtime - "
                + "try again in a few minutes.", description);
    }

    @Test
    void aServerRefusingTheConnectionIsSaidPlainly() {
        ConnectException refused = new ConnectException();
        refused.initCause(new ClosedChannelException());

        assertEquals("Failed to reach Fuzzwork Market Data (couldn't connect to the server - it may be down, or the "
                        + "internet connection is off; try again later)",
                DataUpdater.describe(new IllegalStateException("Failed to reach Fuzzwork Market Data", refused)));
    }

    @Test
    void aServerThatDoesNotAnswerOrCannotBeFoundIsSaidPlainly() {
        HttpConnectTimeoutException timeout = new HttpConnectTimeoutException("HTTP connect timed out");
        timeout.initCause(new ConnectException("HTTP connect timed out"));

        assertEquals("Failed to refresh assets (the server didn't answer in time - try again later)",
                DataUpdater.describe(new IllegalStateException("Failed to refresh assets", timeout)));
        assertEquals("the server's address couldn't be found - check the internet connection",
                DataUpdater.describe(new UnknownHostException("esi.evetech.net")));
    }

    @Test
    void aVeryLongMessageIsCutShort() {
        String description = DataUpdater.describe(new EsiException(500, "x".repeat(2000)));

        assertTrue(description.length() <= 303);
        assertTrue(description.endsWith("..."));
    }

    @Test
    void dataNeverUpdatedCanBeUpdatedRightAway() {
        assertEquals(Instant.EPOCH, DataUpdater.readyAt(ASSETS, Map.of()));
        assertEquals("Click to update all your data.", DataUpdater.status(CATEGORIES, Map.of(), Set.of(), null, NOW));
    }

    @Test
    void theButtonSaysWhatCanBeUpdatedAndWhenTheRestCan() {
        String status = DataUpdater.status(CATEGORIES, Map.of("assets", NOW.minus(Duration.ofMinutes(20))),
                Set.of(), null, NOW);

        assertEquals("Click to update Journal, Skills.\n\nCan be updated again in:\n40 min: Assets", status);
    }

    @Test
    void whenEverythingWasJustUpdatedItSaysWhenTheNextUpdateCanRun() {
        Map<String, Instant> lastRefreshed = Map.of(
                "assets", NOW.minus(Duration.ofMinutes(18)),
                "journal", NOW.minus(Duration.ofMinutes(18)).minusSeconds(20),
                "skills", NOW.minus(Duration.ofMinutes(3)));

        assertEquals("Everything was updated recently. The next update can run in 2 min.\n\n"
                        + "Can be updated again in:\n2 min: Skills\n42 min: Journal, Assets",
                DataUpdater.status(CATEGORIES, lastRefreshed, Set.of(), null, NOW));
    }

    @Test
    void whileUpdatingItSaysWhatRunsAndWhatComesNext() {
        assertEquals("Updating Assets...\nNext: Journal",
                DataUpdater.status(CATEGORIES, Map.of(), Set.of("assets", "journal"), ASSETS, NOW));
    }

    @Test
    void waitsAreRoundedUpToTheMinute() {
        assertEquals("45 s", DataUpdater.waitText(Duration.ofSeconds(45)));
        assertEquals("1 s", DataUpdater.waitText(Duration.ZERO));
        assertEquals("2 min", DataUpdater.waitText(Duration.ofSeconds(61)));
        assertEquals("1 h 00 min", DataUpdater.waitText(Duration.ofHours(1)));
        assertEquals("1 h 01 min", DataUpdater.waitText(Duration.ofSeconds(3601)));
    }

    private void open() {
        List<MockedConstruction<?>> constructions = new ArrayList<>();
        SERVICES.forEach(type -> constructions.add(mockConstruction(type)));
        try {
            context = SavedMarket.open(database -> {
                CharacterDao characters = new CharacterDao(database);
                characters.upsert(PILOT, "Malpais Legate", List.of(), "owner");
                characters.upsert(ALT, "Sabina", List.of(), "owner");
            });
        } finally {
            constructions.forEach(MockedConstruction::close);
        }
        updater = inTheWindow(() -> new DataUpdater(context));
        updater.addFinishedListener(results::add);
    }

    private void start(Collection<String> keys, boolean firstCharacterOnly) {
        inTheWindow(() -> {
            updater.update(keys, firstCharacterOnly);
            return null;
        });
    }

    private Result update(Collection<String> keys, boolean firstCharacterOnly) throws Exception {
        results.clear();
        start(keys, firstCharacterOnly);
        Parts.until(() -> !results.isEmpty() && !updater.busy(), () -> updater.status(Instant.now()));
        return results.getFirst();
    }

    private List<String> ready() {
        return inTheWindow(() -> updater.readyKeys(Instant.now()));
    }

    @Test
    void everythingIsUpdatedInItsOrderForEveryCharacterAndRemembered() throws Exception {
        open();
        List<String> everything = ready();
        assertEquals(updater.categories().stream().map(Category::key).toList(), everything);

        assertEquals(new Result(List.of(), List.of()), update(everything, false));

        InOrder order = inOrder(context.priceService, context.assetService, context.placeNameService,
                context.marketOrderService, context.journalService, context.transactionService,
                context.contractService, context.industryJobService, context.blueprintService,
                context.corporationService, context.corporationTracker, context.trackerSnapshotService,
                context.loyaltyPointService, context.killService, context.miningService, context.planetaryService,
                context.standingService, context.skillService);
        order.verify(context.priceService).refreshPrices();
        for (long character : List.of(PILOT, ALT)) {
            order.verify(context.assetService).refreshAssetsForCharacter(character);
        }
        order.verify(context.placeNameService).findNames(List.of(PILOT, ALT));
        order.verify(context.marketOrderService).refreshOrdersForCharacter(PILOT);
        order.verify(context.marketOrderService).refreshOrdersForCharacter(ALT);
        order.verify(context.journalService).refreshJournalForCharacter(ALT);
        order.verify(context.transactionService).refreshTransactionsForCharacter(ALT);
        order.verify(context.contractService).refreshContractsForCharacter(ALT);
        order.verify(context.industryJobService).refreshJobsForCharacter(ALT);
        order.verify(context.blueprintService).refreshBlueprintsForCharacter(ALT);
        order.verify(context.corporationService).refresh(any(), any());
        order.verify(context.corporationTracker).capture();
        order.verify(context.trackerSnapshotService).captureSnapshot(ALT);
        order.verify(context.loyaltyPointService).refreshLoyaltyPointsForCharacter(ALT);
        order.verify(context.killService).refreshKillsFromLogs();
        order.verify(context.miningService).refreshLedgerForCharacter(ALT);
        order.verify(context.planetaryService).refreshColoniesForCharacter(ALT);
        order.verify(context.standingService).refreshStandingsForCharacter(ALT);
        order.verify(context.skillService).refreshSkillsForCharacter(ALT);
        assertEquals(List.of(), ready());
        assertEquals(Set.copyOf(everything), context.schedulerService.lastRefreshed().keySet());
    }

    @Test
    void whatFailsForOneCharacterIsToldAndTheRestIsStillUpdated() throws Exception {
        open();
        doThrow(new EsiException(502, "Bad gateway")).when(context.assetService).refreshAssetsForCharacter(PILOT);
        doThrow(new AssertionError("a mistake in the app")).when(context.contractService)
                .refreshContractsForCharacter(PILOT);
        doAnswer(call -> call.getArgument(1, List.class).add("Pandemic: no director role"))
                .when(context.corporationService).refresh(any(), any());

        Result result;
        try (LogLines log = new LogLines(DataUpdater.class.getName())) {
            result = update(List.of("assets", "contracts", "corporation", "skills"), false);

            assertEquals(2, log.all().size(), () -> log.all().toString());
        }

        assertEquals(List.of("Assets - Malpais Legate: EVE's servers didn't answer (HTTP 502). Around 11:00 EVE time "
                + "that's the daily downtime - try again in a few minutes.", "Contracts - a mistake in the app",
                "Corporation - Pandemic: no director role"), result.failures());
        verify(context.assetService).refreshAssetsForCharacter(ALT);
        verify(context.skillService).refreshSkillsForCharacter(ALT);
        assertEquals(Set.of("skills"), context.schedulerService.lastRefreshed().keySet());
        assertTrue(ready().containsAll(List.of("assets", "contracts", "corporation")), "they can be tried again");
        assertFalse(ready().contains("skills"));
    }

    @Test
    void aCharacterWhoMustLogInAgainIsLeftOutAndNamed() throws Exception {
        open();
        when(context.authService.characterIdsNeedingLogin()).thenReturn(Set.of(PILOT));

        Result result = update(List.of("assets", "journal", "kills"), false);

        assertEquals(new Result(List.of(), List.of("Malpais Legate")), result);
        verify(context.assetService, never()).refreshAssetsForCharacter(PILOT);
        verify(context.assetService).refreshAssetsForCharacter(ALT);
        assertEquals(Set.of("kills"), context.schedulerService.lastRefreshed().keySet(),
                "the others wait for the login");
    }

    @Test
    void onlyTheFirstCharacterIsUpdatedWhenThatIsAskedFor() throws Exception {
        open();
        doThrow(new IllegalStateException("The database is busy")).when(context.authService)
                .characterIdsNeedingLogin();

        try (LogLines ignored = new LogLines(DataUpdater.class.getName())) {
            assertEquals(new Result(List.of(), List.of()), update(List.of("skills"), true));
        }

        verify(context.skillService).refreshSkillsForCharacter(PILOT);
        verify(context.skillService, never()).refreshSkillsForCharacter(ALT);
    }

    @Test
    void whatIsWaitingIsNotUpdatedTwice() throws Exception {
        open();
        CountDownLatch answered = new CountDownLatch(1);
        doAnswer(call -> answered.await(20, TimeUnit.SECONDS)).when(context.priceService).refreshPrices();
        List<String> shown = new CopyOnWriteArrayList<>();
        Runnable listener = () -> shown.add(updater.status(Instant.now()).lines().findFirst().orElse(""));
        updater.addListener(listener);

        start(List.of("marketPrices", "skills"), false);
        Parts.until(() -> updater.status(Instant.now()).equals("Updating Market Prices...\nNext: Skills"),
                () -> updater.status(Instant.now()));
        start(List.of("marketPrices", "skills"), false);
        assertFalse(ready().contains("skills"), "it is on its way");
        answered.countDown();
        Parts.until(() -> !results.isEmpty() && !updater.busy(), () -> updater.status(Instant.now()));

        verify(context.priceService).refreshPrices();
        verify(context.skillService).refreshSkillsForCharacter(PILOT);
        assertTrue(shown.contains("Updating Skills..."), shown::toString);
        updater.removeListener(listener);
        shown.clear();
        update(List.of("kills"), false);
        assertEquals(List.of(), shown);
    }
}
