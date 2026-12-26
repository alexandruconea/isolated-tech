package com.evefarm.ui;

import com.evefarm.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.model.SkillInfo;
import com.evefarm.model.SkillPlan;
import com.evefarm.model.SkillPlanEntry;
import com.evefarm.model.SkillRequirement;
import com.evefarm.service.SkillCatalogService;
import com.evefarm.service.SkillService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import javax.swing.JList;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkillsPanelTest {

    private static final long PILOT = 42L;
    private static final long SECOND = 43L;
    private static final int GUNNERY = 3300;
    private static final SkillPlan OF_PILOT = new SkillPlan(1, PILOT, "Guns");
    private static final SkillPlan OF_SECOND = new SkillPlan(2, SECOND, "Mining");

    private final CountDownLatch queueIsRead = new CountDownLatch(1);
    private final CountDownLatch plansAreReadAfterTheQueue = new CountDownLatch(1);
    private SkillService skills;
    private SkillsPanel panel;

    @BeforeEach
    void open() throws Exception {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        CharacterDao characters = new CharacterDao(database);
        characters.upsert(PILOT, "Pilot", List.of(), "a");
        characters.upsert(SECOND, "Second", List.of(), "b");
        SkillInfo gunnery = new SkillInfo(GUNNERY, "Gunnery", "Gunnery", "", 1, "Perception", "Willpower", List.of());
        try (MockedConstruction<EsiHttpClient> ignored = mockConstruction(EsiHttpClient.class);
             MockedConstruction<SkillCatalogService> ignoredCatalog = mockConstruction(SkillCatalogService.class,
                     (service, context) -> when(service.catalog()).thenReturn(Map.of(GUNNERY, gunnery)));
             MockedConstruction<SkillService> services = mockConstruction(SkillService.class)) {
            AppContext context = new AppContext(database);
            skills = services.constructed().getFirst();
            when(skills.plans(PILOT)).thenAnswer(call -> {
                if (queueIsRead.getCount() == 0) {
                    plansAreReadAfterTheQueue.countDown();
                }
                return List.of(OF_PILOT);
            });
            when(skills.plans(SECOND)).thenReturn(List.of(OF_SECOND));
            when(skills.skillQueue(PILOT)).thenAnswer(call -> {
                queueIsRead.await();
                return List.of(new SkillRequirement(GUNNERY, 1));
            });
            SwingUtilities.invokeAndWait(() -> {
                panel = new SkillsPanel(context);
                characterCombo().setSelectedItem("Pilot");
            });
        }
        Parts.until(() -> plans().equals(List.of(OF_PILOT)), this::plans);
        SwingUtilities.invokeAndWait(() -> Parts.button(panel, "From Skill Queue").doClick());
    }

    @AfterEach
    void closeWhatOpened() throws Exception {
        queueIsRead.countDown();
        SwingUtilities.invokeAndWait(() -> Stream.of(Window.getWindows()).forEach(Window::dispose));
    }

    private CharacterCombo characterCombo() {
        return Parts.all(panel, CharacterCombo.class).getFirst();
    }

    private List<Object> plans() {
        JList<?> list = Parts.all(panel, JList.class).getFirst();
        return IntStream.range(0, list.getModel().getSize()).<Object>mapToObj(list.getModel()::getElementAt).toList();
    }

    @Test
    void theTrainingQueueGoesIntoThePlanThatIsOpen() {
        assumeFalse(GraphicsEnvironment.isHeadless());

        queueIsRead.countDown();

        verify(skills, timeout(5_000)).saveEntries(OF_PILOT, List.of(new SkillPlanEntry(GUNNERY, 1, true, null)));
    }

    @Test
    void theTrainingQueueOfACharacterThatIsNoLongerOpenChangesNothingOnThePage() throws Exception {
        SwingUtilities.invokeAndWait(() -> characterCombo().setSelectedItem("Second"));
        Parts.until(() -> plans().equals(List.of(OF_SECOND)), this::plans);

        queueIsRead.countDown();
        assertTrue(plansAreReadAfterTheQueue.await(5, TimeUnit.SECONDS), "the queue was read");
        CountDownLatch everythingBeforeIsShown = new CountDownLatch(1);
        BackgroundLoader.load(() -> 1, one -> everythingBeforeIsShown.countDown(), "nothing", failure -> {
        });
        assertTrue(everythingBeforeIsShown.await(5, TimeUnit.SECONDS), "no window waits for an answer");

        assertEquals(List.of(OF_SECOND), plans());
        verify(skills, never()).saveEntries(any(), any());
    }
}
