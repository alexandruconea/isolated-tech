package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.BusyDatabase;
import com.evefarm.db.Database;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.SkillPlanDao;
import com.evefarm.model.SkillInfo;
import com.evefarm.model.SkillPlan;
import com.evefarm.model.SkillPlanEntry;
import com.evefarm.service.SkillCatalogService;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class SkillPlanChangesTest {

    private static final long PILOT = 2_124_165_849L;
    private static final int GUNNERY = 3300;
    private static final int TURRETS = 3301;
    private static final int DRONES = 3436;
    private static final Map<Integer, SkillInfo> CATALOG = Map.of(GUNNERY, skill(GUNNERY, "Gunnery"),
            TURRETS, skill(TURRETS, "Turrets"), DRONES, skill(DRONES, "Drones"));

    private final AtomicReference<SkillPlan> guns = new AtomicReference<>();
    private final List<String> told = new CopyOnWriteArrayList<>();
    private Database database;
    private SkillPlanDao plans;
    private SkillsPanel page;
    private JTable table;

    private static SkillInfo skill(int skillId, String name) {
        return new SkillInfo(skillId, name, "Gunnery", "", 1, "Perception", "Willpower", List.of());
    }

    private static List<SkillPlanEntry> entries(Integer... skillIds) {
        return Arrays.stream(skillIds).map(skillId -> new SkillPlanEntry(skillId, 1, true, null)).toList();
    }

    @BeforeEach
    void open() throws Exception {
        AppContext context;
        try (MockedConstruction<SkillCatalogService> ignored = mockConstruction(SkillCatalogService.class,
                (service, call) -> when(service.catalog()).thenReturn(CATALOG))) {
            context = SavedMarket.open(opened -> {
                database = opened;
                plans = new SkillPlanDao(opened);
                new CharacterDao(opened).upsert(PILOT, "Malpais Legate", List.of(), "owner");
                guns.set(plans.create(PILOT, "Guns"));
                plans.replaceEntries(guns.get().planId(), entries(GUNNERY, TURRETS, DRONES));
                plans.replaceEntries(plans.create(PILOT, "Mining").planId(), entries(DRONES));
            });
        }
        page = inTheWindow(() -> new SkillsPanel(context));
        table = Parts.all(page, JTable.class).getFirst();
        Parts.until(() -> rows().equals(List.of("Gunnery I", "Turrets I", "Drones I")), this::rows);
    }

    private List<String> rows() {
        return Parts.column(table, "Skill");
    }

    private JList<?> planList() {
        return Parts.all(page, JList.class).getFirst();
    }

    private List<String> planNames() {
        return IntStream.range(0, planList().getModel().getSize())
                .mapToObj(i -> planList().getModel().getElementAt(i).toString()).toList();
    }

    private void press(String button) {
        Parts.button(page, button).doClick();
    }

    private void pressOnTheFirstSkill(String button) {
        table.setRowSelectionInterval(0, 0);
        press(button);
    }

    private MockedStatic<JOptionPane> answering(String name) {
        return mockStatic(JOptionPane.class, call -> {
            if (call.getMethod().getName().equals("showInputDialog")) {
                return name;
            }
            if (call.getMethod().getName().equals("showConfirmDialog")) {
                told.add(call.getArgument(1));
                return JOptionPane.YES_OPTION;
            }
            told.add(call.getArgument(1));
            return null;
        });
    }

    @Test
    void aNewPlanDoesNotMakeTheWindowWaitAndIsOpened() throws Exception {
        try (BusyDatabase ignored = new BusyDatabase(database)) {
            inTheWindow(() -> {
                try (MockedStatic<JOptionPane> ignoredDialogs = answering("Industry")) {
                    press("New...");
                }
                return null;
            });
            assertEquals(List.of("Guns", "Mining"), inTheWindow(this::planNames), "it isn't made yet");
        }

        Parts.until(() -> planNames().equals(List.of("Guns", "Industry", "Mining")), this::planNames);
        assertEquals("Industry", inTheWindow(() -> planList().getSelectedValue().toString()));
        assertEquals(List.of(), inTheWindow(this::rows));
    }

    @Test
    void aNameThatIsTakenIsRefused() throws Exception {
        try (LogLines ignored = new LogLines(BackgroundSaver.class.getName())) {
            MockedStatic<JOptionPane> dialogs = inTheWindow(() -> {
                MockedStatic<JOptionPane> made = answering("Mining");
                press("Copy...");
                return made;
            });
            Parts.until(() -> !told.isEmpty(), this::planNames);
            inTheWindow(() -> {
                dialogs.close();
                return null;
            });
        }

        assertEquals(List.of("A plan named 'Mining' already exists for this character"), told);
        assertEquals(List.of("Guns", "Mining"), inTheWindow(this::planNames));
    }

    private void pressAnswering(String button, String name) {
        inTheWindow(() -> {
            try (MockedStatic<JOptionPane> ignored = answering(name)) {
                pressOnTheFirstSkill(button);
            }
            return null;
        });
    }

    @Test
    void aPlanIsRenamedAndStaysOpen() throws Exception {
        pressAnswering("Rename...", "Rockets");

        Parts.until(() -> planNames().equals(List.of("Mining", "Rockets")), this::planNames);
        assertEquals("Rockets", inTheWindow(() -> planList().getSelectedValue().toString()));
        assertEquals(List.of("Gunnery I", "Turrets I", "Drones I"), inTheWindow(this::rows));
    }

    @Test
    void aDeletedPlanLeavesTheNextOneOpen() throws Exception {
        pressAnswering("Delete", null);

        Parts.until(() -> planNames().equals(List.of("Mining")), this::planNames);
        assertEquals(List.of("Delete the plan 'Guns'?"), told);
        assertEquals(List.of("Drones I"), inTheWindow(this::rows));
    }

    @Test
    void notesAreKeptWithTheirSkill() {
        pressAnswering("Notes...", " for the Gila ");
        BackgroundSaver.finish();
        assertEquals("for the Gila", plans.entries(guns.get().planId()).getFirst().notes());

        pressAnswering("Notes...", null);
        pressAnswering("Notes...", " ");
        BackgroundSaver.finish();
        assertEquals(entries(GUNNERY, TURRETS, DRONES), plans.entries(guns.get().planId()));
    }

    @Test
    void quickChangesAreShownAtOnceAndAllAreSaved() throws Exception {
        try (BusyDatabase ignored = new BusyDatabase(database)) {
            inTheWindow(() -> {
                pressOnTheFirstSkill("Remove");
                planList().setSelectedIndex(1);
                planList().setSelectedIndex(0);
                pressOnTheFirstSkill("Move Down");
                return null;
            });
            assertEquals(List.of("Drones I", "Turrets I"), inTheWindow(this::rows));
        }

        BackgroundSaver.finish();
        assertEquals(entries(DRONES, TURRETS), plans.entries(guns.get().planId()));
    }

    @Test
    void whatWasReadBeforeAChangeDoesNotBringTheOldPlanBack() throws Exception {
        inTheWindow(() -> {
            page.onShown();
            Thread.sleep(300);
            pressOnTheFirstSkill("Remove");
            return null;
        });

        CountDownLatch everythingBeforeIsShown = new CountDownLatch(1);
        BackgroundLoader.load(() -> 1, one -> everythingBeforeIsShown.countDown(), "nothing", failure -> {
        });
        assertTrue(everythingBeforeIsShown.await(5, TimeUnit.SECONDS));
        assertEquals(List.of("Turrets I", "Drones I"), inTheWindow(this::rows));
    }

    @Test
    void aChangeThatCannotBeSavedIsTakenBack() throws Exception {
        database.transaction("Failed to break the plans", connection -> {
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TRIGGER full BEFORE INSERT ON skill_plan_entry "
                        + "BEGIN SELECT RAISE(ABORT, 'the disk is full'); END");
            }
        });
        try (LogLines log = new LogLines(BackgroundSaver.class.getName())) {
            MockedStatic<JOptionPane> dialogs = inTheWindow(() -> {
                MockedStatic<JOptionPane> made = answering("");
                pressOnTheFirstSkill("Remove");
                return made;
            });
            Parts.until(() -> !told.isEmpty() && rows().size() == 3, this::rows);
            inTheWindow(() -> {
                dialogs.close();
                return null;
            });

            assertEquals(List.of("Couldn't save the plan: Failed to save skill plan " + guns.get().planId()), told);
            assertEquals(List.of("WARNING: Couldn't save the plan"), log.all());
        }
        assertEquals(List.of("Gunnery I", "Turrets I", "Drones I"), inTheWindow(this::rows));
    }
}
