package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.CharacterAccelerator;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.OwnedSkill;
import com.evefarm.model.PlanRow;
import com.evefarm.model.SkillInfo;
import com.evefarm.model.SkillPlan;
import com.evefarm.model.SkillPlanEntry;
import com.evefarm.model.SkillRequirement;
import com.evefarm.service.SkillCatalogService.ItemRequirements;
import com.evefarm.service.SkillPlanText;
import com.evefarm.service.SkillPlanner;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.ClipboardText;
import com.evefarm.ui.base.Icons;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.base.WrapFlowLayout;
import com.evefarm.ui.column.ColumnCopySupport;
import com.evefarm.ui.column.ColumnVisibilitySupport;
import com.evefarm.ui.column.TableStyler;
import com.evefarm.ui.scale.Borders;
import com.evefarm.ui.scale.Layouts;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Toolkit;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

public final class SkillsPanel extends TabPanel {

    private static final String TABLE_KEY = "skillPlan";
    private static final int DEFAULT_DIVIDER = 230;
    private static final Runnable NOTHING = () -> {
    };

    private final AppContext appContext;
    private final CharacterCombo characterCombo;
    private final SkillsHeader header = new SkillsHeader(this, this::acceleratorEnds);
    private final SkillPlanList plans;
    private final SkillPlanTotals totals;
    private final JLabel hintLabel = UiColors.mutedLabel(" ");
    private final JButton addSkillButton = new JButton("Add Skills...", Icons.ADD);
    private final JButton removeButton = new JButton("Remove", Icons.REMOVE);
    private final JButton moveUpButton = new JButton("Move Up", Icons.MOVE_UP);
    private final JButton moveDownButton = new JButton("Move Down", Icons.MOVE_DOWN);
    private final JButton notesButton = new JButton("Notes...", Icons.NOTEBOOK);
    private final JButton importButton = new JButton("Import...", Icons.LOAD);
    private final JButton queueButton = new JButton("From Skill Queue", Icons.LOAD);
    private final JButton exportButton = new JButton("Copy as Text", Icons.CLIPBOARD);
    private final PlanTableModel tableModel = new PlanTableModel();
    private final JTable table = new JTable(tableModel);
    private final EmptyHint planHint = EmptyHint.in(table);
    private final JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
    private final Timer hintClearer = new Timer(4000, e -> hintLabel.setText(" "));
    private final AtomicInteger loadGeneration = new AtomicInteger();

    private Map<Integer, SkillInfo> catalog = Map.of();
    private CharacterSkills skills;
    private CharacterAttributes attributes = CharacterAttributes.NONE;
    private Map<Integer, OwnedSkill> owned = Map.of();
    private Map<Integer, Integer> trained = Map.of();
    private SkillPlan plan;
    private Map<Long, List<SkillPlanEntry>> planEntries = new HashMap<>();
    private List<SkillPlanEntry> entries = List.of();
    private int changes;
    private Runnable whenLoaded = NOTHING;
    private boolean updatingCharacters;

    public SkillsPanel(AppContext appContext) {
        this.appContext = appContext;
        characterCombo = new CharacterCombo(appContext.characterService);
        plans = new SkillPlanList(this, appContext.skillService, this::selectedCharacter, this::showPlan,
                this::loadCharacter);
        totals = new SkillPlanTotals(appContext.priceService);
        buildUi();
        postInit();
    }

    private void postInit() {
        TableStyler.style(table);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        ColumnVisibilitySupport.install(table, tableModel, TABLE_KEY, appContext.tableColumnStateDao);
        ColumnCopySupport.install(table, tableModel);
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());

        characterCombo.addActionListener(e -> {
            if (!updatingCharacters) {
                loadCharacter();
            }
        });
        addSkillButton.addActionListener(e -> addSkills());
        removeButton.addActionListener(e -> removeSelected());
        moveUpButton.addActionListener(e -> moveSelected(-1));
        moveDownButton.addActionListener(e -> moveSelected(1));
        notesButton.addActionListener(e -> editNotes());
        importButton.addActionListener(e -> importText());
        queueButton.addActionListener(e -> importQueue());
        queueButton.setToolTipText("Adds the skills in the character's training queue in EVE to this plan");
        exportButton.addActionListener(e -> exportText());
        hintClearer.setRepeats(false);
        DividerMemory.install(split, appContext.settingsDao, SettingsDao.SKILLS_DIVIDER, DEFAULT_DIVIDER);
        reloadCharacters(true);
    }

    @Override
    public void onShown() {
        reloadCharacters(false);
    }

    @Override
    public void refreshCharacterFilter() {
        reloadCharacters(true);
    }

    private void reloadCharacters(boolean selectMain) {
        updatingCharacters = true;
        try {
            characterCombo.reload(selectMain);
        } finally {
            updatingCharacters = false;
        }
        loadCharacter();
    }

    private EveCharacter selectedCharacter() {
        return characterCombo.selectedCharacter();
    }

    private record Loaded(Map<Integer, SkillInfo> catalog, CharacterSkills skills, CharacterAccelerator accelerator,
                          List<SkillPlan> plans, Map<Long, List<SkillPlanEntry>> entries) {
    }

    private void loadCharacter() {
        EveCharacter character = selectedCharacter();
        int known = changes;
        BackgroundLoader.load(loadGeneration, () -> loadData(character), loaded -> {
            if (known == changes) {
                apply(loaded);
            } else {
                loadCharacter();
            }
        }, "the skills tab", failure -> {
            plans.openNoOther();
            whenLoaded = NOTHING;
            hintLabel.setText("Couldn't load the skills - see the log");
        });
    }

    private Loaded loadData(EveCharacter character) {
        Map<Integer, SkillInfo> skillCatalog = appContext.skillCatalogService.catalog();
        if (character == null) {
            return new Loaded(skillCatalog, null, null, List.of(), Map.of());
        }
        CharacterSkills characterSkills = appContext.skillService.skills(character.characterId()).orElse(null);
        CharacterAccelerator characterAccelerator = characterSkills == null ? null
                : appContext.skillService.accelerator(character.characterId()).orElse(null);
        return new Loaded(skillCatalog, characterSkills, characterAccelerator,
                appContext.skillService.plans(character.characterId()),
                appContext.skillService.entriesByPlan(character.characterId()));
    }

    private void apply(Loaded loaded) {
        catalog = loaded.catalog();
        planEntries = new HashMap<>(loaded.entries());
        skills = loaded.skills();
        attributes = skills == null ? CharacterAttributes.NONE : skills.attributes();
        owned = skills == null ? Map.of() : skills.skills().stream()
                .collect(Collectors.toMap(OwnedSkill::skillId, skill -> skill, (a, b) -> a));
        trained = new HashMap<>();
        owned.values().forEach(skill -> trained.put(skill.skillId(), skill.trainedLevel()));
        header.show(selectedCharacter(), skills, loaded.accelerator());
        showPlan(plans.show(loaded.plans(), plan));
        Runnable next = whenLoaded;
        whenLoaded = NOTHING;
        next.run();
    }

    private void acceleratorEnds(CharacterAccelerator accelerator, Instant end) {
        save("save when the accelerator ends", () -> appContext.skillService.setAcceleratorEnd(accelerator, end));
        refreshTable();
    }

    private void showPlan(SkillPlan selected) {
        plan = selected;
        List<SkillPlanEntry> saved = plan == null ? List.of() : planEntries.getOrDefault(plan.planId(), List.of());
        entries = SkillPlanner.withoutTrained(saved, trained);
        if (entries.size() != saved.size()) {
            saveEntries();
            flashHint((saved.size() - entries.size()) + " trained skill level(s) were taken off the plan.");
        }
        refreshTable();
    }

    private void setEntries(List<SkillPlanEntry> updated) {
        entries = updated;
        saveEntries();
        refreshTable();
    }

    private void saveEntries() {
        SkillPlan changed = plan;
        List<SkillPlanEntry> updated = entries;
        planEntries.put(changed.planId(), updated);
        save("save the plan", () -> appContext.skillService.saveEntries(changed, updated));
    }

    private void save(String what, Runnable work) {
        changes++;
        BackgroundSaver.save(this, "Skill Plan", what, work, NOTHING, this::loadCharacter);
    }

    private void refreshTable() {
        long totalSp = skills == null ? 0 : skills.totalSp();
        List<PlanRow> rows = SkillPlanner.rows(entries, catalog, owned, attributes,
                header.acceleratorBonus(), header.acceleratorEnd(), totalSp, Instant.now());
        tableModel.setRows(rows);
        TableStyler.packColumns(table);
        if (rows.isEmpty()) {
            planHint.say(plan == null ? plans.isEmpty() ? "No plans yet.\nClick New... on the left to make one."
                    : "Choose a plan on the left."
                    : "This plan is empty.\nClick Add Skills..., Import... or From Skill Queue.");
        }
        totals.show(rows, booksToBuy(), skills);
        updateButtons();
    }

    private Set<Integer> booksToBuy() {
        return entries.stream().map(SkillPlanEntry::skillId).filter(id -> !owned.containsKey(id))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private void updateButtons() {
        boolean hasPlan = plan != null;
        plans.offer(selectedCharacter() != null, hasPlan);
        int[] rows = table.getSelectedRows();
        addSkillButton.setEnabled(hasPlan);
        importButton.setEnabled(hasPlan);
        queueButton.setEnabled(hasPlan);
        exportButton.setEnabled(hasPlan && !entries.isEmpty());
        removeButton.setEnabled(hasPlan && rows.length > 0);
        moveUpButton.setEnabled(hasPlan && rows.length == 1 && rows[0] > 0);
        moveDownButton.setEnabled(hasPlan && rows.length == 1 && rows[0] < entries.size() - 1);
        notesButton.setEnabled(hasPlan && rows.length == 1);
    }

    private boolean catalogReady() {
        if (!catalog.isEmpty()) {
            return true;
        }
        JOptionPane.showMessageDialog(this, "The list of EVE's skills isn't downloaded yet.\n"
                + "Run Update > Skills once, then try again.", "Skills", JOptionPane.INFORMATION_MESSAGE);
        return false;
    }

    private boolean skillsReady() {
        if (skills != null) {
            return true;
        }
        EveCharacter character = selectedCharacter();
        String name = character == null ? "this character" : character.characterName();
        JOptionPane.showMessageDialog(this, "No skills are saved for " + name + " yet.\n"
                + "Run Update > Skills first, so the plan knows what " + name + " has trained and how fast "
                + "it learns.", "Skills", JOptionPane.INFORMATION_MESSAGE);
        return false;
    }

    private void addSkills() {
        if (plan == null || !catalogReady() || !skillsReady()) {
            return;
        }
        new SkillBrowserDialog(SwingUtilities.getWindowAncestor(this), plan.name(), catalog, trained,
                new SkillBrowserDialog.PlanAccess() {
                    @Override
                    public int plannedLevel(int skillId) {
                        return entries.stream().filter(entry -> entry.skillId() == skillId)
                                .mapToInt(SkillPlanEntry::level).max().orElse(0);
                    }

                    @Override
                    public void add(int skillId, int level) {
                        setEntries(SkillPlanner.add(entries, catalog, trained, skillId, level));
                    }
                }).setVisible(true);
    }

    private void removeSelected() {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0) {
            return;
        }
        List<SkillPlanEntry> selected = new ArrayList<>();
        for (int row : rows) {
            selected.add(entries.get(table.convertRowIndexToModel(row)));
        }
        List<SkillPlanEntry> updated = entries;
        for (SkillPlanEntry entry : selected) {
            int index = updated.indexOf(entry);
            if (index >= 0) {
                updated = SkillPlanner.remove(updated, catalog, trained, index);
            }
        }
        int extra = entries.size() - updated.size() - selected.size();
        if (extra > 0 && JOptionPane.showConfirmDialog(this, "This also takes off " + extra
                        + " skill level(s) that need it, or that only the removed skills needed. Continue?",
                "Remove Skills", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        setEntries(updated);
    }

    private void moveSelected(int delta) {
        int[] rows = table.getSelectedRows();
        if (rows.length != 1) {
            return;
        }
        int from = rows[0];
        int to = from + delta;
        List<SkillPlanEntry> moved = SkillPlanner.move(entries, catalog, trained, from, to);
        if (moved == entries) {
            Toolkit.getDefaultToolkit().beep();
            flashHint(delta < 0 ? "It can't go above a skill it needs." : "It can't go below a skill that needs it.");
            return;
        }
        setEntries(moved);
        table.setRowSelectionInterval(to, to);
        table.setColumnSelectionInterval(0, table.getColumnCount() - 1);
    }

    private void editNotes() {
        int[] rows = table.getSelectedRows();
        if (rows.length != 1) {
            return;
        }
        int index = rows[0];
        SkillPlanEntry entry = entries.get(index);
        Object answer = JOptionPane.showInputDialog(this, "Notes:", "Skill Notes", JOptionPane.PLAIN_MESSAGE,
                null, null, entry.notes() == null ? "" : entry.notes());
        if (answer == null) {
            return;
        }
        String notes = answer.toString().strip();
        List<SkillPlanEntry> updated = new ArrayList<>(entries);
        updated.set(index, entry.withNotes(notes.isEmpty() ? null : notes));
        setEntries(updated);
    }

    private void importText() {
        if (plan == null || !catalogReady() || !skillsReady()) {
            return;
        }
        String text = SkillPlanImport.askForText(this, plan.name());
        if (text.isBlank()) {
            return;
        }
        long planId = plan.planId();
        Map<Integer, SkillInfo> known = catalog;
        importButton.setEnabled(false);
        BackgroundLoader.load(() -> SkillPlanImport.read(text, known, appContext.skillCatalogService), imported -> {
            updateButtons();
            if (isOpen(planId)) {
                applyImport(imported);
            }
        }, "the skills to import", failure -> {
            updateButtons();
            if (isOpen(planId)) {
                JOptionPane.showMessageDialog(this, "Couldn't import: " + failure.getMessage(), "Import",
                        JOptionPane.WARNING_MESSAGE);
            }
        });
    }

    private void importQueue() {
        EveCharacter character = selectedCharacter();
        if (plan == null || character == null || !catalogReady()) {
            return;
        }
        long planId = plan.planId();
        queueButton.setEnabled(false);
        BackgroundLoader.load(() -> {
            List<SkillRequirement> queue = appContext.skillService.skillQueue(character.characterId());
            appContext.skillService.refreshSkillsForCharacter(character.characterId());
            return queue;
        }, queue -> {
            updateButtons();
            if (isOpen(planId)) {
                whenLoaded = () -> addQueue(planId, character, queue);
                loadCharacter();
            }
        }, "the skill queue", failure -> {
            updateButtons();
            if (isOpen(planId)) {
                JOptionPane.showMessageDialog(this, "Couldn't read the skill queue: " + failure.getMessage(),
                        "Skill Queue", JOptionPane.WARNING_MESSAGE);
            }
        });
    }

    private void addQueue(long planId, EveCharacter character, List<SkillRequirement> queue) {
        if (!isOpen(planId)) {
            return;
        }
        if (queue.isEmpty()) {
            JOptionPane.showMessageDialog(this, "The training queue of " + character.characterName()
                    + " is empty in EVE.", "Skill Queue", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        applyImport(new ItemRequirements(queue, List.of()));
    }

    private boolean isOpen(long planId) {
        return plan != null && plan.planId() == planId;
    }

    private void applyImport(ItemRequirements imported) {
        int before = entries.size();
        setEntries(SkillPlanImport.add(imported, entries, catalog, trained));
        JOptionPane.showMessageDialog(this, SkillPlanImport.summary(entries.size() - before, imported.unknownNames()),
                "Import", JOptionPane.INFORMATION_MESSAGE);
    }

    private void exportText() {
        if (ClipboardText.copy(this, SkillPlanText.export(entries, catalog))) {
            flashHint("Copied " + entries.size() + " skill level(s) as text, one per line.");
        }
    }

    private void flashHint(String text) {
        hintLabel.setText(text);
        hintClearer.restart();
    }

    private void buildUi() {
        setLayout(new BorderLayout());

        JPanel planToolbar = new JPanel(new WrapFlowLayout(4, 4));
        for (JButton button : List.of(addSkillButton, removeButton, moveUpButton, moveDownButton, notesButton,
                importButton, queueButton, exportButton)) {
            planToolbar.add(button);
        }
        JPanel right = new JPanel(Layouts.border(0, 2));
        right.setBorder(Borders.empty(0, 4, 8, 8));
        right.add(planToolbar, BorderLayout.NORTH);
        right.add(new JScrollPane(table), BorderLayout.CENTER);
        right.add(totals.lines(), BorderLayout.SOUTH);

        split.setLeftComponent(plans.pane());
        split.setRightComponent(right);
        split.setBorder(BorderFactory.createEmptyBorder());

        add(header.rows(characterCombo, hintLabel), BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
        updateButtons();
    }
}
