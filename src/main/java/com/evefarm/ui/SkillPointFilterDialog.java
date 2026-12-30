package com.evefarm.ui;

import com.evefarm.model.EveCharacter;
import com.evefarm.model.SkillPointFilter;
import com.evefarm.service.CharacterService;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.TrackerHistoryService;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.BackgroundSaver;
import com.evefarm.ui.base.Dialogs;
import com.evefarm.ui.base.Inputs;
import com.evefarm.ui.base.MainCharacterMarks;
import com.evefarm.ui.base.UiColors;
import com.evefarm.ui.scale.Layouts;
import com.evefarm.ui.scale.Scale;

import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.ScrollPaneConstants;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.Window;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.evefarm.ui.scale.Scale.px;

public final class SkillPointFilterDialog extends JDialog {

    private static final String TITLE = "Skill Point Filters";
    private static final int SCROLL_BAR_ROOM = 24;

    private final TrackerHistoryService trackerHistoryService;
    private final CharacterService characterService;
    private final ItemIconService itemIconService;
    private final Map<Long, JCheckBox> enabledBoxes = new LinkedHashMap<>();
    private final Map<Long, JSpinner> minimumSpinners = new LinkedHashMap<>();

    static void open(Window owner, TrackerHistoryService trackerHistoryService, CharacterService characterService,
                     ItemIconService itemIconService) {
        BackgroundLoader.loadToOpen(owner, TITLE, trackerHistoryService::skillPointFilters,
                filters -> new SkillPointFilterDialog(owner, trackerHistoryService, characterService,
                        itemIconService, filters).setVisible(true), "the skill point filters");
    }

    SkillPointFilterDialog(Window owner, TrackerHistoryService trackerHistoryService, CharacterService characterService,
                           ItemIconService itemIconService, Map<Long, SkillPointFilter> filters) {
        super(owner, TITLE, ModalityType.APPLICATION_MODAL);
        this.trackerHistoryService = trackerHistoryService;
        this.characterService = characterService;
        this.itemIconService = itemIconService;
        buildUi(filters);
        pack();
        setLocationRelativeTo(owner);
    }

    private void buildUi(Map<Long, SkillPointFilter> filters) {
        Long mainCharacterId = characterService.mainCharacterId().orElse(null);
        JPanel rows = new JPanel(Layouts.gridBag());
        JLabel extraHeader = UiColors.mutedLabel("Extra SP kept");
        extraHeader.setToolTipText("Skill points above 5,000,000 that you never want to extract");
        addRow(rows, 0, UiColors.mutedLabel("Character"), UiColors.mutedLabel("Tracked"), extraHeader);

        for (EveCharacter character : characterService.listCharactersMainFirst()) {
            long characterId = character.characterId();
            SkillPointFilter filter = filters.getOrDefault(characterId, SkillPointFilter.AT_FIRST);
            JLabel name = new JLabel(character.characterName(), MainCharacterMarks.portrait(
                    itemIconService, mainCharacterId, characterId, ItemIconService.RENDER_SIZE),
                    SwingConstants.LEADING);
            name.setIconTextGap(8);
            name.putClientProperty("html.disable", Boolean.TRUE);
            JCheckBox enabledBox = new JCheckBox("", filter.enabled());
            JSpinner minimumSpinner = Inputs.whole(
                    new SpinnerNumberModel(filter.minimumSp(), 0L, 2_000_000_000L, 500_000L));
            enabledBoxes.put(characterId, enabledBox);
            minimumSpinners.put(characterId, minimumSpinner);
            addRow(rows, enabledBoxes.size(), name, enabledBox, minimumSpinner);
        }

        JPanel top = new JPanel(new BorderLayout());
        top.add(rows, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(top, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        Scale.follow(scroll, "preferred", () -> {
            Dimension size = rows.getPreferredSize();
            scroll.setPreferredSize(new Dimension(size.width + px(SCROLL_BAR_ROOM),
                    Math.clamp(size.height, px(120), px(420))));
        });

        Dialogs.fill(this, scroll, Dialogs.confirming(this, Dialogs.save(this::onSave), Dialogs.cancel(this)));
    }

    private static void addRow(JPanel rows, int row, JComponent... cells) {
        GridBagConstraints place = new GridBagConstraints();
        place.gridy = row;
        place.anchor = GridBagConstraints.WEST;
        for (JComponent cell : cells) {
            place.insets = new Insets(3, 0, 3, cell == cells[cells.length - 1] ? 0 : 28);
            rows.add(cell, place);
        }
    }

    private void onSave() {
        Map<Long, SkillPointFilter> filters = new HashMap<>();
        enabledBoxes.forEach((characterId, enabledBox) -> filters.put(characterId, new SkillPointFilter(
                enabledBox.isSelected(), ((Number) minimumSpinners.get(characterId).getValue()).longValue())));
        BackgroundSaver.save(this, TITLE, "save the filters",
                () -> trackerHistoryService.saveSkillPointFilters(filters), this::dispose);
    }
}
