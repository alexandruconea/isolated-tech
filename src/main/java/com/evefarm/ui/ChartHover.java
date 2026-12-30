package com.evefarm.ui;

import com.evefarm.ui.base.Shapes;
import com.evefarm.ui.base.UiColors;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

import static com.evefarm.ui.scale.Scale.px;

final class ChartHover {

    private static final int BOX_GAP = 14;
    private static final int PADDING = 10;
    private static final int ROW_GAP = 4;
    private static final int NAME_GAP = 6;
    private static final int COLUMN_GAP = 18;
    private static final int DOT = 8;
    private static final int RING = 11;
    private static final int ARC = 10;

    record Row(String name, String value, Color color) {
    }

    static void paintLine(Graphics2D g, Rectangle2D area, double x) {
        g.setColor(UiColors.withAlpha(foreground(), 90));
        g.setStroke(Shapes.thinLine());
        g.draw(new Line2D.Double(x, area.getMinY(), x, area.getMaxY()));
    }

    static void paintDot(Graphics2D g, double x, double y, Color color, Color background) {
        g.setColor(background);
        g.fill(circle(x, y, RING));
        g.setColor(color);
        g.fill(circle(x, y, DOT));
    }

    private static Ellipse2D circle(double x, double y, double size) {
        double wide = px(size);
        return new Ellipse2D.Double(x - wide / 2, y - wide / 2, wide, wide);
    }

    static void paintBox(Graphics2D g, Rectangle2D area, double x, double mouseY, String title, List<Row> rows,
                         Color background) {
        boolean dark = FlatLaf.isLafDark();
        Color foreground = foreground();
        Font font = UIManager.getFont("Label.font");
        if (font == null) {
            font = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
        }
        Font bold = font.deriveFont(Font.BOLD);
        FontMetrics metrics = g.getFontMetrics(font);
        FontMetrics boldMetrics = g.getFontMetrics(bold);
        int rowHeight = metrics.getHeight();
        int nameWidth = 0;
        int valueWidth = 0;
        for (Row row : rows) {
            nameWidth = Math.max(nameWidth, metrics.stringWidth(row.name()));
            valueWidth = Math.max(valueWidth, boldMetrics.stringWidth(row.value()));
        }
        int padding = px(PADDING);
        int names = px(DOT) + px(NAME_GAP);
        int width = 2 * padding + Math.max(boldMetrics.stringWidth(title),
                names + nameWidth + px(COLUMN_GAP) + valueWidth);
        int height = 2 * padding + rowHeight + px(ROW_GAP) + rows.size() * rowHeight;

        double boxX = x + px(BOX_GAP);
        if (boxX + width > area.getMaxX()) {
            boxX = Math.max(area.getMinX(), x - px(BOX_GAP) - width);
        }
        double boxY = Math.max(area.getMinY(), Math.min(mouseY - height / 2.0, area.getMaxY() - height));

        g.setColor(new Color(0, 0, 0, dark ? 90 : 28));
        g.fill(Shapes.box(boxX + px(1), boxY + px(2), width, height, ARC));
        Shape box = Shapes.box(boxX, boxY, width, height, ARC);
        g.setColor(dark ? UiColors.blend(Color.WHITE, background, 0.08) : Color.WHITE);
        g.fill(box);
        g.setColor(UiColors.withAlpha(foreground, dark ? 70 : 45));
        g.setStroke(Shapes.thinLine());
        g.draw(box);

        g.setFont(bold);
        g.setColor(foreground);
        g.drawString(title, (float) (boxX + padding), (float) (boxY + padding + metrics.getAscent()));
        double rowY = boxY + padding + rowHeight + px(ROW_GAP);
        for (Row row : rows) {
            if (row.color() != null) {
                g.setColor(row.color());
                g.fill(circle(boxX + padding + px((double) DOT) / 2, rowY + rowHeight / 2.0, DOT));
            }
            g.setColor(foreground);
            g.setFont(font);
            g.drawString(row.name(), (float) (boxX + padding + names), (float) (rowY + metrics.getAscent()));
            g.setFont(bold);
            g.drawString(row.value(), (float) (boxX + width - padding - boldMetrics.stringWidth(row.value())),
                    (float) (rowY + metrics.getAscent()));
            rowY += rowHeight;
        }
    }

    private static Color foreground() {
        return UiColors.themed("Label.foreground", FlatLaf.isLafDark() ? Color.LIGHT_GRAY : Color.BLACK);
    }

    private ChartHover() {
    }
}
