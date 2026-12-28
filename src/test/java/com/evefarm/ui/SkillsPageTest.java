package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.dao.AcceleratorDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.PriceCacheDao;
import com.evefarm.db.dao.PriceCacheDao.AverageAdjusted;
import com.evefarm.db.dao.SkillPlanDao;
import com.evefarm.model.CharacterAccelerator;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.OwnedSkill;
import com.evefarm.model.SkillInfo;
import com.evefarm.model.SkillPlanEntry;
import com.evefarm.model.SkillRequirement;
import com.evefarm.service.InjectorCalculator;
import com.evefarm.service.SkillCatalogService;
import com.evefarm.service.SkillCatalogService.ItemRequirements;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import java.awt.Component;
import java.awt.Container;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class SkillsPageTest {

    private static final long PILOT = 2_124_165_849L;
    private static final int GUNNERY = 3300;
    private static final int TURRETS = 3301;
    private static final int DRONES = 3436;
    private static final Map<Integer, SkillInfo> CATALOG = Map.of(GUNNERY, skill(GUNNERY, "Gunnery", 1),
            TURRETS, skill(TURRETS, "Turrets", 1, new SkillRequirement(GUNNERY, 1)),
            DRONES, skill(DRONES, "Drones", 5));
    private static final OwnedSkill SOME_GUNNERY = new OwnedSkill(GUNNERY, 1_415, 2, 2);
    private static final CharacterAccelerator ACCELERATOR = new CharacterAccelerator(PILOT, 55_583, "Master at Arms",
            10, Instant.parse("2026-10-01T10:00:00Z"), null, false);
    private static final String EMPTY = "<html><center>This plan is empty.<br>Click Add Skills..., Import... or From "
            + "Skill Queue.</center></html>";
    private static final Consumer<Database> NOTHING_MORE = database -> {
    };

    private final List<String> told = new CopyOnWriteArrayList<>();
    private Database database;
    private SkillsPanel page;
    private JTable table;

    private static SkillInfo skill(int skillId, String name, int rank, SkillRequirement... needs) {
        return new SkillInfo(skillId, name, "Gunnery", "", rank, "Perception", "Willpower", List.of(needs));
    }

    private static CharacterSkills skills(long unallocated, Integer bonusRemaps, String nextRemap,
                                          OwnedSkill... owned) {
        return new CharacterSkills(PILOT, List.of(owned), new CharacterAttributes(17, 20, 21, 27, 24), List.of(),
                6_000_000, unallocated, bonusRemaps, null, nextRemap, "2026-12-01T10:00:00Z");
    }

    private static SkillPlanEntry entry(int skillId, int level) {
        return new SkillPlanEntry(skillId, level, true, null);
    }

    private void open(Consumer<Database> alsoSave) {
        AppContext context;
        try (MockedConstruction<SkillCatalogService> ignored = mockConstruction(SkillCatalogService.class,
                (service, call) -> {
                    when(service.catalog()).thenReturn(CATALOG);
                    when(service.requirementsOfItems(List.of("Rifter", "Hammerhead II"))).thenReturn(
                            new ItemRequirements(List.of(new SkillRequirement(TURRETS, 1)), List.of("Hammerhead II")));
                    when(service.requirementsOfItems(List.of("Unknown"))).thenThrow(
                            new IllegalStateException("no such ship"));
                })) {
            context = SavedMarket.open(opened -> {
                database = opened;
                alsoSave.accept(opened);
            });
        }
        page = inTheWindow(() -> new SkillsPanel(context));
        table = Parts.all(page, JTable.class).getFirst();
    }

    private void open(CharacterSkills skills, Consumer<Database> alsoSave, SkillPlanEntry... entries) {
        open(opened -> {
            new CharacterDao(opened).upsert(PILOT, "Malpais Legate", List.of(), "owner");
            SkillPlanDao plans = new SkillPlanDao(opened);
            plans.replaceEntries(plans.create(PILOT, "Guns").planId(), List.of(entries));
            if (skills != null) {
                new CharacterSkillDao(opened).save(skills);
            }
            alsoSave.accept(opened);
        });
    }

    private void waitFor(String text) throws Exception {
        Parts.until(() -> Parts.texts(page).contains(text), () -> Parts.texts(page));
    }

    private List<String> rows() {
        return Parts.column(table, "Skill");
    }

    private void press(String button, String typed, int answer) {
        inTheWindow(() -> {
            try (MockedStatic<JOptionPane> ignored = mockStatic(JOptionPane.class, call -> {
                switch (call.getMethod().getName()) {
                    case "showInputDialog" -> {
                        return typed;
                    }
                    case "showConfirmDialog" -> {
                        if (call.getArgument(1) instanceof Container content) {
                            Parts.all(content, JTextArea.class).getFirst().setText(typed);
                        }
                        return answer;
                    }
                    default -> {
                        told.add(call.getArgument(1));
                        return null;
                    }
                }
            })) {
                Parts.button(page, button).doClick();
            }
            return null;
        });
    }

    private void importText(String text) throws Exception {
        MockedStatic<JOptionPane> messages = inTheWindow(() -> mockStatic(JOptionPane.class, call -> {
            if (call.getMethod().getName().equals("showConfirmDialog")) {
                Parts.all(call.<Container>getArgument(1), JTextArea.class).getFirst().setText(text);
                return JOptionPane.OK_OPTION;
            }
            told.add(call.getArgument(1));
            return null;
        }));
        inTheWindow(() -> {
            Parts.button(page, "Import...").doClick();
            return null;
        });
        Parts.until(() -> !told.isEmpty(), () -> told);
        inTheWindow(() -> {
            messages.close();
            return null;
        });
    }

    @Test
    void thePageSaysWhatTheCharacterLearnsWith() throws Exception {
        open(skills(50_000, 2, "2026-01-01T10:00:00Z", SOME_GUNNERY), NOTHING_MORE);

        waitFor("Charisma 17  ·  Intelligence 20  ·  Memory 21  ·  Perception 27  ·  Willpower 24");
        waitFor("6,000,000 SP  ·  50,000 unallocated  ·  remap available  ·  2 bonus remaps");
        waitFor(EMPTY);
        assertFalse(Parts.button(page, "Accelerator...").isVisible());
    }

    @Test
    void anAlphaCloneIsToldThatTheTimesAreThoseOfOmega() throws Exception {
        String nextRemap = "2099-05-04T10:00:00Z";
        open(skills(0, 1, nextRemap, new OwnedSkill(GUNNERY, 45_255, 4, 3)), NOTHING_MORE);

        waitFor("Charisma 17  ·  Intelligence 20  ·  Memory 21  ·  Perception 27  ·  Willpower 24"
                + "  ·  Alpha clone - times assume Omega");
        waitFor("6,000,000 SP  ·  0 unallocated  ·  next remap " + PlanTableModel.formatDate(Instant.parse(nextRemap))
                + "  ·  1 bonus remap");
    }

    @Test
    void aRemapDateThatCannotBeReadIsSaidToBeUnknown() throws Exception {
        open(skills(0, null, "soon"), NOTHING_MORE);

        waitFor("6,000,000 SP  ·  0 unallocated  ·  remap date unknown");
    }

    @Test
    void aCharacterWithoutSavedSkillsIsToldToUpdateThem() throws Exception {
        open(null, NOTHING_MORE, entry(GUNNERY, 1));

        waitFor("No skills saved yet for Malpais Legate. Run Update > Skills.");
        Parts.until(() -> rows().equals(List.of("Gunnery I")), this::rows);
        press("Add Skills...", null, JOptionPane.OK_OPTION);
        press("Import...", null, JOptionPane.OK_OPTION);

        String missing = "No skills are saved for Malpais Legate yet.\nRun Update > Skills first, so the plan knows "
                + "what Malpais Legate has trained and how fast it learns.";
        assertEquals(List.of(missing, missing), told);
    }

    @Test
    void withoutACharacterThePageAsksForOne() throws Exception {
        open(NOTHING_MORE);

        waitFor("Add a character first from File > Characters.");
        waitFor("<html><center>No plans yet.<br>Click New... on the left to make one.</center></html>");
        assertFalse(Parts.button(page, "New...").isEnabled());
    }

    @Test
    void theEndOfAnAcceleratorIsTypedAsEveShowsIt() throws Exception {
        open(skills(0, 0, null, SOME_GUNNERY), opened -> new AcceleratorDao(opened).save(ACCELERATOR),
                entry(GUNNERY, 3));
        waitFor("Master at Arms +10  ·  end unknown - training times assume it lasts");
        assertEquals(List.of("2h 48m"), inTheWindow(() -> Parts.column(table, "Training Time")));

        press("Accelerator...", "whenever", JOptionPane.OK_OPTION);
        assertEquals(List.of("That isn't a time left or a date Isolated Tech understands."), told);
        press("Accelerator...", null, JOptionPane.CANCEL_OPTION);
        waitFor("Master at Arms +10  ·  end unknown - training times assume it lasts");

        press("Accelerator...", "2099-10-25 18:00", JOptionPane.OK_OPTION);
        waitFor("Master at Arms +10  ·  until 2099-10-25 18:00");
        assertEquals(List.of("2h 48m"), inTheWindow(() -> Parts.column(table, "Training Time")));
        BackgroundSaver.finish();
        CharacterAccelerator saved = new AcceleratorDao(database).find(PILOT).orElseThrow();
        assertEquals("2099-10-25 18:00", PlanTableModel.formatDate(saved.endsAt()));
        assertTrue(saved.setByUser());

        press("Accelerator...", "2026-01-01 10:00", JOptionPane.OK_OPTION);
        waitFor("Master at Arms +10  ·  ended 2026-01-01 10:00");
        assertEquals(List.of("4h 34m"), inTheWindow(() -> Parts.column(table, "Training Time")));
    }

    @Test
    void anAcceleratorTheAppWorkedOutItselfEndsOnlyAboutThen() throws Exception {
        Instant end = Instant.parse("2099-10-25T18:00:00Z");
        open(skills(0, 0, null), opened -> new AcceleratorDao(opened).save(new CharacterAccelerator(PILOT, null, null,
                4, Instant.EPOCH, end, false)));

        waitFor("Accelerator +4  ·  until about " + PlanTableModel.formatDate(end));
    }

    @Test
    void thePlanSaysWhatItTakesAndWhatItCosts() throws Exception {
        open(skills(1_000, 0, null, SOME_GUNNERY), opened -> new PriceCacheDao(opened).replaceAll(
                Map.of(TURRETS, new AverageAdjusted(2_000_000.0, null), DRONES, new AverageAdjusted(500_000.0, null),
                        InjectorCalculator.LARGE_SKILL_INJECTOR, new AverageAdjusted(900e6, null),
                        InjectorCalculator.SMALL_SKILL_INJECTOR, new AverageAdjusted(200e6, null))),
                entry(GUNNERY, 3), entry(TURRETS, 1), entry(DRONES, 5));

        waitFor("Skill books to buy: 2 (2,500,000.00 ISK)");
        waitFor("Skill injectors to finish it now: 2 Large + 4 Small (1,120,000 SP)  ·  2,600,000,000.00 ISK");
        String totals = Parts.texts(page).stream().filter(text -> text.contains("skill levels")).findFirst().orElse("");
        assertTrue(totals.matches("3 skill levels  ·  1,060,560 SP  ·  \\d+d \\d+h \\d+m  ·  finishes [-0-9]+ [:0-9]+"),
                totals);
    }

    @Test
    void aPlanTheUnallocatedPointsCoverNeedsNoInjectors() throws Exception {
        open(skills(50_000, 0, null, SOME_GUNNERY), NOTHING_MORE, entry(GUNNERY, 3));

        waitFor("No skill books to buy.");
        waitFor("The unallocated skill points cover the whole plan.");
    }

    @Test
    void injectorsWithoutAPriceAreSaidToHaveNone() throws Exception {
        open(skills(0, 0, null, SOME_GUNNERY), NOTHING_MORE, entry(GUNNERY, 3));

        waitFor("Skill injectors to finish it now: 1 Small (80,000 SP)  ·  price unknown");
    }

    @Test
    void aSkillListIsImportedWithWhatItNeeds() throws Exception {
        open(skills(0, 0, null), NOTHING_MORE);
        waitFor(EMPTY);

        importText("Turrets II\nCooking 3\n");

        assertEquals(List.of("Added 3 skill level(s).\n\nNot recognized:\nCooking 3"), told);
        assertEquals(List.of("Gunnery I", "Turrets I", "Turrets II"), inTheWindow(this::rows));
    }

    @Test
    void aShipFitIsImportedWithTheSkillsItsPartsNeed() throws Exception {
        open(skills(0, 0, null, SOME_GUNNERY), NOTHING_MORE);
        waitFor(EMPTY);

        importText("[Rifter, Cheap]\n\nHammerhead II x5\n");

        assertEquals(List.of("Added 1 skill level(s).\n\nNot recognized:\nHammerhead II"), told);
        assertEquals(List.of("Turrets I"), inTheWindow(this::rows));
    }

    @Test
    void aShipFitThatCannotBeReadIsSaid() throws Exception {
        open(skills(0, 0, null, SOME_GUNNERY), NOTHING_MORE);
        waitFor(EMPTY);

        try (LogLines ignored = new LogLines(BackgroundLoader.class.getName())) {
            importText("[Unknown, Cheap]\n");
        }

        assertEquals(List.of("Couldn't import: no such ship"), told);
        assertTrue(Parts.button(page, "Import...").isEnabled());
    }

    @Test
    void anImportThatIsLeftChangesNothing() throws Exception {
        open(skills(0, 0, null), NOTHING_MORE, entry(DRONES, 1));
        Parts.until(() -> rows().equals(List.of("Drones I")), this::rows);

        press("Import...", "Gunnery 1", JOptionPane.CANCEL_OPTION);
        press("Import...", " ", JOptionPane.OK_OPTION);

        assertTrue(Parts.button(page, "Import...").isEnabled());
        assertEquals(List.of(), told);
        assertEquals(List.of("Drones I"), inTheWindow(this::rows));
    }

    @Test
    void aPlanIsCopiedAsText() throws Exception {
        open(skills(0, 0, null, SOME_GUNNERY), NOTHING_MORE, entry(GUNNERY, 3), entry(DRONES, 1));
        Parts.until(() -> rows().size() == 2, this::rows);

        inTheWindow(() -> {
            try (MockedStatic<ClipboardText> clipboard = mockStatic(ClipboardText.class)) {
                clipboard.when(() -> ClipboardText.copy(any(Component.class), any()))
                        .thenAnswer(call -> told.add(call.getArgument(1)));
                Parts.button(page, "Copy as Text").doClick();
            }
            return null;
        });

        assertEquals(List.of("Gunnery 3\nDrones 1\n"), told);
        waitFor("Copied 2 skill level(s) as text, one per line.");
    }

    @Test
    void skillsAreAddedFromTheListOfAllSkills() throws Exception {
        open(skills(0, 0, null, SOME_GUNNERY), NOTHING_MORE, entry(GUNNERY, 3));
        Parts.until(() -> rows().size() == 1, this::rows);

        List<Integer> planned = inTheWindow(() -> {
            SkillBrowserDialog.PlanAccess[] plan = new SkillBrowserDialog.PlanAccess[1];
            try (MockedConstruction<SkillBrowserDialog> ignored = mockConstruction(SkillBrowserDialog.class,
                    (window, call) -> plan[0] = (SkillBrowserDialog.PlanAccess) call.arguments().get(4))) {
                Parts.button(page, "Add Skills...").doClick();
            }
            plan[0].add(DRONES, 2);
            return List.of(plan[0].plannedLevel(GUNNERY), plan[0].plannedLevel(DRONES), plan[0].plannedLevel(TURRETS));
        });

        assertEquals(List.of(3, 2, 0), planned);
        assertEquals(List.of("Gunnery III", "Drones I", "Drones II"), inTheWindow(this::rows));
    }
}
