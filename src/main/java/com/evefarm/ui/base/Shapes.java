package com.evefarm.ui.base;

import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

import static com.evefarm.ui.scale.Scale.px;
import static com.evefarm.ui.scale.Scale.thin;

public final class Shapes {

    static final String CUT_CORNERS = "Component.cutCorners";
    static final String LARGEST_ARC = "Component.largestArc";

    public static boolean cutCorners() {
        return UIManager.getBoolean(CUT_CORNERS);
    }

    public static int arc(int wanted) {
        return UIManager.get(LARGEST_ARC) instanceof Integer largest ? Math.min(wanted, largest) : wanted;
    }

    public static Shape box(double x, double y, double width, double height, int arc) {
        return cutCorners() ? cutBox(x, y, width, height, px(arc)) : round(x, y, width, height, px(arc(arc)));
    }

    public static Shape cell(double x, double y, double width, double height, int arc) {
        return cutCorners() ? new Rectangle2D.Double(x, y, width, height)
                : round(x, y, width, height, px(arc(arc)));
    }

    // the middle of a thin line along the edge of a box, all of it inside
    public static Shape edge(double x, double y, double width, double height, int arc) {
        double thin = thin(1);
        return box(x + thin / 2, y + thin / 2, width - thin, height - thin, arc);
    }

    public static Stroke thinLine() {
        return new BasicStroke(thin(1));
    }

    public static Shape boxAt100(double x, double y, double width, double height, int arc) {
        return cutCorners() ? cutBox(x, y, width, height, arc) : round(x, y, width, height, arc(arc));
    }

    public static Shape cellAt100(double x, double y, double width, double height, int arc) {
        return cutCorners() ? new Rectangle2D.Double(x, y, width, height) : round(x, y, width, height, arc(arc));
    }

    private static Shape round(double x, double y, double width, double height, int arc) {
        return new RoundRectangle2D.Double(x, y, width, height, arc, arc);
    }

    public static Path2D cutBox(double x, double y, double width, double height, double corner) {
        double cut = Math.max(0, Math.min(corner, Math.min(width, height) / 2));
        Path2D box = new Path2D.Double();
        box.moveTo(x, y);
        box.lineTo(x + width, y);
        box.lineTo(x + width, y + height - cut);
        box.lineTo(x + width - cut, y + height);
        box.lineTo(x, y + height);
        box.closePath();
        return box;
    }

    private Shapes() {
    }
}
