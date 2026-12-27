package com.evefarm.ui;

import com.evefarm.model.EveCharacter;
import com.evefarm.service.CharacterService;
import com.evefarm.service.CloneService;
import com.evefarm.service.ItemIconService;
import com.evefarm.util.IskFormatter;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public final class ClonesPanel extends TabPanel {

    private record Loaded(List<CloneService.Overview> overviews, List<String> unread, Instant now) {
    }

    private static final String ALL_CHARACTERS = "All characters";
    private static final int REFRESH_MILLIS = 60_000;
    private static final int CARD_GAP = 12;

    private final CloneService cloneService;
    private final CharacterService characterService;
    private final ItemIconService icons;
    private final Clock clock;
    private final AtomicInteger generation = new AtomicInteger();
    private final CharacterCombo characterCombo;
    private final JLabel summaryLabel = UiColors.mutedLabel(" ");
    private final JLabel unreadLabel = UiColors.mutedLabel("");
    private final JPanel cards = new JPanel(new ResponsiveGrid(CARD_GAP));
    private final EmptyHint hint = EmptyHint.alone();
    private final Set<String> opened = new HashSet<>();
    private Loaded loaded;

    public ClonesPanel(CloneService cloneService, CharacterService characterService, ItemIconService itemIconService) {
        this(cloneService, characterService, itemIconService, Clock.systemUTC());
    }

    ClonesPanel(CloneService cloneService, CharacterService characterService, ItemIconService icons, Clock clock) {
        this.cloneService = cloneService;
        this.characterService = characterService;
        this.icons = icons;
        this.clock = clock;
        this.characterCombo = new CharacterCombo(characterService, List.of(ALL_CHARACTERS));
        buildUi();
        characterCombo.addActionListener(e -> showClones());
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
        JPanel filters = new JPanel(new WrapFlowLayout(12, 4));
        filters.add(WrapFlowLayout.group(new JLabel("Character:"), characterCombo));
        JPanel notes = new JPanel(new WrapFlowLayout(12, 2));
        notes.add(summaryLabel);
        notes.add(unreadLabel);
        unreadLabel.setIcon(Icons.WARNING);
        unreadLabel.setVisible(false);

        JPanel top = new JPanel(new BorderLayout());
        top.setBorder(BorderFactory.createEmptyBorder(4, 6, 0, 10));
        top.add(filters, BorderLayout.NORTH);
        top.add(notes, BorderLayout.CENTER);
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

    private void load() {
        BackgroundLoader.load(generation, this::read, result -> {
            loaded = result;
            showClones();
        }, "the jump clones");
    }

    private Loaded read() {
        List<EveCharacter> characters = characterService.listCharactersMainFirst();
        List<CloneService.Overview> overviews = cloneService.overviews(characters);
        Set<Long> read = new HashSet<>();
        overviews.forEach(overview -> read.add(overview.characterId()));
        List<String> unread = characters.stream()
                .filter(character -> !read.contains(character.characterId()))
                .map(EveCharacter::characterName)
                .toList();
        return new Loaded(overviews, unread, clock.instant());
    }

    private void showClones() {
        if (loaded == null) {
            return;
        }
        String chosen = characterCombo.selectedName();
        boolean everyone = chosen == null || ALL_CHARACTERS.equals(chosen);
        List<CloneService.Overview> shown = loaded.overviews().stream()
                .filter(overview -> everyone || overview.characterName().equals(chosen))
                .toList();

        CloneCard card = new CloneCard(icons, loaded.now(), opened::contains, this::toggle);
        cards.removeAll();
        shown.forEach(overview -> cards.add(card.component(overview)));

        summaryLabel.setText(shown.isEmpty() ? " " : summary(shown, loaded.now()));
        List<String> unread = loaded.unread().stream().filter(name -> everyone || name.equals(chosen)).toList();
        unreadLabel.setVisible(!unread.isEmpty() && !shown.isEmpty());
        if (!unread.isEmpty()) {
            String who = unread.size() > 3 ? unread.size() + " characters" : String.join(", ", unread);
            unreadLabel.setText("Run Update > Skills to read the clones of " + who + ".");
        }
        boolean none = shown.isEmpty();
        if (none) {
            hint.say(loaded.overviews().isEmpty() || everyone
                    ? "No clones yet.\nRun Update > Skills to read them from EVE."
                    : "The clones of " + chosen + " haven't been read yet.\nRun Update > Skills to read them.");
        }
        cards.setVisible(!none);
        hint.setVisible(none);
        cards.revalidate();
        cards.repaint();
    }

    private void toggle(String key) {
        if (!opened.remove(key)) {
            opened.add(key);
        }
        showClones();
    }

    static String summary(List<CloneService.Overview> overviews, Instant now) {
        int jumpClones = overviews.stream().mapToInt(overview -> overview.jumpClones().size()).sum();
        long ready = overviews.stream().filter(overview -> CloneCard.canJump(overview, now)).count();
        double worth = overviews.stream().mapToDouble(CloneCard::worth).sum();
        String text = jumpClones + (jumpClones == 1 ? " jump clone" : " jump clones") + "  ·  "
                + ready + " of " + overviews.size()
                + (overviews.size() == 1 ? " character" : " characters") + " can jump now";
        return worth > 0 ? text + "  ·  " + IskFormatter.format(worth) + " in implants" : text;
    }
}
