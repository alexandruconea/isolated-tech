package com.evefarm.ui;

import com.evefarm.auth.OAuthConfig;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import com.evefarm.service.CharacterService;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.PlanetReport;
import com.evefarm.service.PlanetaryService;
import com.evefarm.util.DateUtil;
import com.evefarm.util.IskFormatter;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public final class PlanetaryPanel extends TabPanel {

    enum Sort {
        URGENCY("Urgency"),
        CHARACTER("Character"),
        PLANET("Planet");

        private final String label;

        Sort(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private record Colony(PlanetColony colony, List<PlanetReport.Problem> problems) {

        boolean needsAttention(Instant at) {
            return problems.stream().anyMatch(problem -> problem.urgency(at) != PlanetReport.Urgency.LATER);
        }
    }

    private record Loaded(List<Colony> colonies, PlanetCatalog catalog, Map<Integer, Double> prices,
                          List<String> withoutScope, Instant now) {
    }

    private record Shown(Colony colony, PlanetReport.Snapshot snapshot) {
    }

    private static final String ALL_CHARACTERS = "All characters";
    private static final int FAST_FORWARD_HOURS = 14 * 24;
    private static final int REFRESH_MILLIS = 60_000;
    private static final int SETTLE_MILLIS = 80;
    private static final int CARD_GAP = 12;

    private final PlanetaryService planetaryService;
    private final CharacterService characterService;
    private final SettingsDao settingsDao;
    private final ItemIconService icons;
    private final Clock clock;
    private final AtomicInteger generation = new AtomicInteger();
    private final CharacterCombo characterCombo;
    private final JComboBox<Sort> sortCombo = new JComboBox<>(Sort.values());
    private final JCheckBox onlyAttentionBox = new JCheckBox("Only colonies that need attention");
    private final JSlider forwardSlider = new JSlider(0, FAST_FORWARD_HOURS, 0);
    private final JLabel whenLabel = new JLabel();
    private final JButton nowButton = new JButton("Back to Now");
    private final JLabel summaryLabel = UiColors.mutedLabel(" ");
    private final JLabel scopeLabel = new JLabel();
    private final JPanel cards = new JPanel(new ResponsiveGrid(CARD_GAP));
    private final EmptyHint hint = EmptyHint.alone();
    private final Timer settle = new Timer(SETTLE_MILLIS, e -> showColonies());
    private Loaded loaded;

    public PlanetaryPanel(PlanetaryService planetaryService, CharacterService characterService, SettingsDao settingsDao,
                          ItemIconService itemIconService) {
        this(planetaryService, characterService, settingsDao, itemIconService, Clock.systemUTC());
    }

    PlanetaryPanel(PlanetaryService planetaryService, CharacterService characterService, SettingsDao settingsDao,
                   ItemIconService icons, Clock clock) {
        this.planetaryService = planetaryService;
        this.characterService = characterService;
        this.settingsDao = settingsDao;
        this.icons = icons;
        this.clock = clock;
        this.characterCombo = new CharacterCombo(characterService, List.of(ALL_CHARACTERS));
        buildUi();
        readChoices();
        listen();
        characterCombo.reload(true);
        load();
        new Timer(REFRESH_MILLIS, e -> {
            if (isShowing()) {
                load();
            }
        }).start();
    }

    @Override
    public void onShown() {
        characterCombo.reload(false);
        load();
    }

    @Override
    public void refreshCharacterFilter() {
        characterCombo.reload(true);
        load();
    }

    private void buildUi() {
        setLayout(new BorderLayout());
        ComboSizing.options(sortCombo);
        forwardSlider.setMajorTickSpacing(24);
        forwardSlider.setPaintTicks(true);
        Hashtable<Integer, JLabel> marks = new Hashtable<>();
        marks.put(0, new JLabel("now"));
        marks.put(FAST_FORWARD_HOURS / 2, new JLabel("+7d"));
        marks.put(FAST_FORWARD_HOURS, new JLabel("+14d"));
        forwardSlider.setLabelTable(marks);
        forwardSlider.setPaintLabels(true);
        forwardSlider.setPreferredSize(new Dimension(280, forwardSlider.getPreferredSize().height));
        forwardSlider.setToolTipText("See your colonies as they will be later, if you change nothing: what stops, "
                + "what fills up and when");
        forwardSlider.getAccessibleContext().setAccessibleName("Fast-forward");
        whenLabel.setText("In 14d 0h (0000-00-00 00:00)");
        whenLabel.setPreferredSize(whenLabel.getPreferredSize());

        JPanel filters = new JPanel(new WrapFlowLayout(12, 4));
        filters.add(WrapFlowLayout.group(new JLabel("Character:"), characterCombo));
        filters.add(WrapFlowLayout.group(new JLabel("Sort by:"), sortCombo));
        filters.add(onlyAttentionBox);

        JPanel forward = new JPanel(new WrapFlowLayout(6, 4));
        JLabel forwardLabel = new JLabel("Fast-forward:");
        forwardLabel.setLabelFor(forwardSlider);
        forward.add(forwardLabel);
        forward.add(forwardSlider);
        forward.add(nowButton);
        forward.add(whenLabel);

        JPanel notes = new JPanel(new WrapFlowLayout(12, 2));
        notes.add(summaryLabel);
        notes.add(scopeLabel);
        scopeLabel.setIcon(Icons.WARNING);
        scopeLabel.setVisible(false);

        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(4, 6, 0, 10));
        top.add(filters, BorderLayout.NORTH);
        top.add(forward, BorderLayout.CENTER);
        top.add(notes, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        cards.setOpaque(false);
        hint.setMinimumSize(new Dimension());
        hint.setVisible(false);
        FillViewportPanel content = new FillViewportPanel(new BorderLayout());
        content.setBorder(BorderFactory.createEmptyBorder(6, 12, 12, 12));
        content.add(cards, BorderLayout.NORTH);
        content.add(hint, BorderLayout.CENTER);
        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll, BorderLayout.CENTER);
    }

    private void readChoices() {
        settingsDao.getEnum(SettingsDao.PLANETARY_SORT, Sort.class).ifPresent(sortCombo::setSelectedItem);
        onlyAttentionBox.setSelected("true".equals(
                settingsDao.getOrDefault(SettingsDao.PLANETARY_ONLY_ATTENTION, "false")));
        updateWhen();
    }

    private void listen() {
        settle.setRepeats(false);
        characterCombo.addActionListener(e -> showColonies());
        sortCombo.addActionListener(e -> {
            settingsDao.set(SettingsDao.PLANETARY_SORT, sort().name());
            showColonies();
        });
        onlyAttentionBox.addActionListener(e -> {
            settingsDao.set(SettingsDao.PLANETARY_ONLY_ATTENTION, String.valueOf(onlyAttentionBox.isSelected()));
            showColonies();
        });
        forwardSlider.addChangeListener(e -> {
            updateWhen();
            if (forwardSlider.getValueIsAdjusting()) {
                settle.restart();
            } else {
                settle.stop();
                showColonies();
            }
        });
        nowButton.addActionListener(e -> forwardSlider.setValue(0));
    }

    private void load() {
        BackgroundLoader.load(generation, this::read, result -> {
            loaded = result;
            updateWhen();
            showColonies();
        }, "the planetary colonies");
    }

    private Loaded read() {
        Instant now = clock.instant();
        PlanetCatalog catalog = planetaryService.catalog();
        List<Colony> colonies = planetaryService.colonies().stream()
                .map(colony -> new Colony(colony, PlanetReport.problems(colony, catalog, now)))
                .toList();
        List<String> withoutScope = characterService.listCharactersMainFirst().stream()
                .filter(character -> character.scopes() == null
                        || !character.scopes().contains(OAuthConfig.PLANETS_SCOPE))
                .map(EveCharacter::characterName)
                .toList();
        return new Loaded(colonies, catalog, planetaryService.prices(), withoutScope, now);
    }

    private void showColonies() {
        if (loaded == null) {
            return;
        }
        Instant at = loaded.now().plus(Duration.ofHours(forwardSlider.getValue()));
        String chosen = characterCombo.selectedName();
        boolean everyone = chosen == null || ALL_CHARACTERS.equals(chosen);
        List<Shown> mine = loaded.colonies().stream()
                .filter(colony -> everyone || colony.colony().characterName().equals(chosen))
                .map(colony -> new Shown(colony, PlanetReport.snapshot(colony.colony(), loaded.catalog(), at)))
                .toList();
        long attention = mine.stream().filter(shown -> shown.colony().needsAttention(at)).count();
        double stored = mine.stream()
                .flatMap(shown -> shown.snapshot().storages().stream())
                .mapToDouble(storage -> PlanetaryCard.value(storage.contents(), loaded.prices()))
                .sum();

        PlanetaryCard card = new PlanetaryCard(icons, loaded.catalog(), loaded.prices(), loaded.now(), at);
        cards.removeAll();
        mine.stream()
                .filter(shown -> !onlyAttentionBox.isSelected() || shown.colony().needsAttention(at))
                .sorted(order(sort(), at))
                .forEach(shown -> cards.add(card.component(shown.colony().colony(), shown.colony().problems(),
                        shown.snapshot())));

        summaryLabel.setText(mine.isEmpty() ? " " : summary(mine.size(), attention, stored));
        showScopes(everyone ? null : chosen);
        boolean none = cards.getComponentCount() == 0;
        if (none) {
            hint.say(emptyText(loaded.colonies().isEmpty(), mine.isEmpty(), chosen));
        }
        cards.setVisible(!none);
        hint.setVisible(none);
        cards.revalidate();
        cards.repaint();
    }

    private void showScopes(String chosen) {
        List<String> missing = loaded.withoutScope().stream()
                .filter(name -> chosen == null || name.equals(chosen))
                .toList();
        scopeLabel.setVisible(!missing.isEmpty());
        if (!missing.isEmpty()) {
            String who = missing.size() > 3 ? missing.size() + " characters" : String.join(", ", missing);
            scopeLabel.setText("Add " + who + " again in File > Characters... to read "
                    + (missing.size() == 1 ? "this character's" : "their") + " colonies.");
        }
    }

    private Sort sort() {
        return sortCombo.getSelectedItem() instanceof Sort chosen ? chosen : Sort.URGENCY;
    }

    private static Comparator<Shown> order(Sort sort, Instant at) {
        Comparator<Shown> character = Comparator.comparing(
                (Shown shown) -> shown.colony().colony().characterName(), String.CASE_INSENSITIVE_ORDER);
        Comparator<Shown> planet = Comparator.comparing(
                (Shown shown) -> PlanetReport.colonyName(shown.colony().colony()), String.CASE_INSENSITIVE_ORDER);
        return switch (sort) {
            case CHARACTER -> character.thenComparing(planet);
            case PLANET -> planet.thenComparing(character);
            case URGENCY -> Comparator
                    .comparingInt((Shown shown) -> rank(shown.colony(), at))
                    .thenComparing(shown -> nextEvent(shown.colony()))
                    .thenComparing(character)
                    .thenComparing(planet);
        };
    }

    private static int rank(Colony colony, Instant at) {
        return colony.problems().stream()
                .mapToInt(problem -> problem.urgency(at).ordinal())
                .min()
                .orElse(PlanetReport.Urgency.values().length);
    }

    private static Instant nextEvent(Colony colony) {
        return colony.problems().stream()
                .map(problem -> problem.at() == null ? Instant.MIN : problem.at())
                .min(Comparator.naturalOrder())
                .orElse(Instant.MAX);
    }

    static String summary(int colonies, long attention, double stored) {
        String text = colonies + (colonies == 1 ? " colony" : " colonies") + "  ·  "
                + (attention == 0 ? "none needs attention"
                : attention + (attention == 1 ? " needs attention" : " need attention"));
        return stored > 0 ? text + "  ·  " + IskFormatter.format(stored) + " in storage" : text;
    }

    private static String emptyText(boolean noColonies, boolean noneOfTheCharacter, String chosen) {
        if (noColonies) {
            return "No planetary colonies yet.\nRun Update > Planetary Colonies to read them from EVE.\nA character "
                    + "added before Isolated Tech read planets has to be added again in File > Characters...";
        }
        if (noneOfTheCharacter) {
            return chosen + " has no planetary colonies.";
        }
        return "No colony needs attention.\nUntick \"Only colonies that need attention\" to see them all.";
    }

    private void updateWhen() {
        int hours = forwardSlider.getValue();
        nowButton.setEnabled(hours > 0);
        Instant now = loaded == null ? clock.instant() : loaded.now();
        whenLabel.setText(hours == 0 ? "Now"
                : "In " + DateUtil.span(Duration.ofHours(hours)) + " ("
                + DateUtil.format(now.plus(Duration.ofHours(hours))) + ")");
    }
}
