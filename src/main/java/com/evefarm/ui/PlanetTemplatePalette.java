package com.evefarm.ui;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.service.PlanetTemplateEdit;
import com.evefarm.ui.base.ButtonSizing;
import com.evefarm.util.Text;

import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

// the buildings to add to a template: a click adds one, or it is dragged to its place
final class PlanetTemplatePalette extends JPanel {

    private static final int PICTURE = 24;
    private static final Map<PlanetBuilding, String> NAMES = new EnumMap<>(Map.of(
            PlanetBuilding.EXTRACTOR, "Extractor",
            PlanetBuilding.BASIC_FACTORY, "Basic Industry",
            PlanetBuilding.ADVANCED_FACTORY, "Advanced Industry",
            PlanetBuilding.HIGH_TECH_FACTORY, "High-Tech Plant",
            PlanetBuilding.STORAGE, "Storage",
            PlanetBuilding.LAUNCHPAD, "Launchpad"));

    private final transient ItemIconService icons;
    private final transient PlanetTemplateEdit edit;
    private final Map<PlanetBuilding, JButton> buttons = new EnumMap<>(PlanetBuilding.class);
    private transient PlanetType type;

    PlanetTemplatePalette(ItemIconService icons, PlanetTemplateEdit edit, PlanetTemplateCanvas canvas,
                          Consumer<PlanetBuilding> onAdded) {
        super(new BorderLayout());
        this.icons = icons;
        this.edit = edit;
        NAMES.forEach((kind, name) -> {
            JButton button = new JButton(name);
            button.setHorizontalAlignment(SwingConstants.LEADING);
            button.addActionListener(e -> onAdded.accept(kind));
            MouseAdapter drag = new Drag(kind, button, canvas);
            button.addMouseListener(drag);
            button.addMouseMotionListener(drag);
            buttons.put(kind, button);
        });
        add(ButtonSizing.column(4, buttons.values().toArray(JButton[]::new)), BorderLayout.NORTH);
    }

    void show(PlanetType newType) {
        if (newType == type) {
            return;
        }
        type = newType;
        buttons.forEach((kind, button) -> {
            boolean canBuild = edit.canBuild(kind, type);
            button.setEnabled(canBuild);
            if (canBuild) {
                button.setIcon(icons.liveImage(EveImage.item(edit.typeId(kind, type)), PICTURE));
            }
            button.setToolTipText(kind.title() + ", " + Text.count(kind.cpu()) + " CPU, " + Text.count(kind.power())
                    + " power\n" + (canBuild ? "Click to add one, or drag it to its place"
                    : "Only for Barren and Temperate planets"));
        });
    }

    private final class Drag extends MouseAdapter {

        private final PlanetBuilding kind;
        private final JButton button;
        private final PlanetTemplateCanvas canvas;
        private boolean isHeld;

        private Drag(PlanetBuilding kind, JButton button, PlanetTemplateCanvas canvas) {
            this.kind = kind;
            this.button = button;
            this.canvas = canvas;
        }

        @Override
        public void mousePressed(MouseEvent e) {
            isHeld = SwingUtilities.isLeftMouseButton(e) && button.isEnabled();
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (isHeld) {
                canvas.hold(kind, type, onCanvas(e));
            }
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            if (isHeld && SwingUtilities.isLeftMouseButton(e)) {
                isHeld = false;
                canvas.letGo(kind, onCanvas(e));
            }
        }

        private Point onCanvas(MouseEvent e) {
            return SwingUtilities.convertPoint(button, e.getPoint(), canvas);
        }
    }
}
