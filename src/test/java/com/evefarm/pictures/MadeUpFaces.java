package com.evefarm.pictures;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MadeUpFaces {

    private record Look(int cloth, int light, int dark, int skin, int hair) {
    }

    private static final Pattern MADE_UP = Pattern.compile("/(characters|corporations)/(9\\d{7})/\\w+");
    private static final int SIZE = 64;
    private static final Look[] LOOKS = {
            new Look(0x27405c, 0x9fc3e6, 0x1b2a3a, 0xe3b79a, 0x5a2f22),
            new Look(0x5a3d2b, 0xe0b98c, 0x2e1f17, 0xc98f6b, 0x1f1a18),
            new Look(0x2f5a4c, 0xa7dcc4, 0x17302a, 0xf0cfb4, 0xb9793a),
            new Look(0x4b2f5e, 0xd2a8e6, 0x261733, 0xa8714f, 0x120f14),
            new Look(0x5c2a35, 0xeba3ad, 0x33151b, 0xe6bfa2, 0xc9c4bb),
            new Look(0x3a4a24, 0xc6d79a, 0x1d2612, 0xd7a27f, 0x3b2a1f),
            new Look(0x24505a, 0x9edbe6, 0x122b31, 0x8a5a3e, 0x0e0d10)};

    static Optional<byte[]> picture(String path) {
        Matcher asked = MADE_UP.matcher(path);
        if (!asked.matches()) {
            return Optional.empty();
        }
        return Optional.of(drawn(Integer.parseInt(asked.group(2)),
                asked.group(1).equals("characters") ? MadeUpFaces::face : MadeUpFaces::emblem));
    }

    private static byte[] drawn(int id, BiConsumer<Graphics2D, Integer> drawing) {
        BufferedImage picture = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = picture.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(SIZE / 100.0, SIZE / 100.0);
        drawing.accept(g, id);
        g.dispose();
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        try {
            ImageIO.write(picture, "png", png);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return png.toByteArray();
    }

    private static void face(Graphics2D g, int id) {
        Look look = LOOKS[id % LOOKS.length];
        int cut = id / 7 % 4;
        g.setPaint(new RadialGradientPaint(new Point2D.Double(62, 30), 95, new float[] {0, 1},
                new Color[] {mixed(look.cloth, look.light, 0.35), new Color(look.dark)}));
        g.fillRect(0, 0, 100, 100);
        if (cut % 2 == 1) {
            fill(g, new Color(look.hair), new RoundRectangle2D.Double(27, 20, 46, 58, 40, 40));
        }
        fill(g, mixed(look.dark, look.cloth, 0.4), new RoundRectangle2D.Double(12, 74, 76, 60, 46, 46));
        fill(g, mixed(look.cloth, look.light, 0.55), shape(38, 74, 50, 90, 62, 74, 66, 76, 50, 97, 34, 76));
        fill(g, mixed(look.skin, 0, 0.22), new RoundRectangle2D.Double(41, 58, 18, 22, 10, 10));
        Shape head = new Ellipse2D.Double(32, 22, 36, 46);
        fill(g, new Color(look.skin), head);
        g.setPaint(new GradientPaint(32, 0, new Color(0, 0, 0, 90), 56, 0, new Color(0, 0, 0, 0)));
        g.fill(head);
        Area hair = new Area(new Ellipse2D.Double(30, 17, 40, 48));
        hair.subtract(new Area(switch (cut) {
            case 0 -> new Rectangle2D.Double(0, 34, 100, 60);
            case 1 -> new Ellipse2D.Double(36, 30, 40, 60);
            case 2 -> new Rectangle2D.Double(0, 29, 100, 60);
            default -> new Ellipse2D.Double(24, 31, 40, 60);
        }));
        fill(g, new Color(look.hair), hair);
        if (id % 3 == 0) {
            fill(g, new Color(look.light), new RoundRectangle2D.Double(33, 42, 34, 7, 5, 5));
        } else {
            fill(g, new Color(20, 20, 24, 200), new Ellipse2D.Double(40, 43, 5, 4));
            fill(g, new Color(20, 20, 24, 200), new Ellipse2D.Double(55, 43, 5, 4));
            g.setColor(new Color(60, 20, 20, 130));
            g.setStroke(new BasicStroke(1.6f));
            g.draw(new Line2D.Double(46, 58, 54, 58));
        }
    }

    private static void emblem(Graphics2D g, int id) {
        fill(g, new Color(0x3f8fb0), shape(50, 4, 92, 20, 88, 62, 50, 96, 12, 62, 8, 20));
        g.setColor(new Color(0xe8eef2));
        g.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(50, 24, 50, 74));
        g.draw(new Line2D.Double(36, 38, 64, 38));
        g.draw(new Arc2D.Double(26, 34, 48, 42, 200, 140, Arc2D.OPEN));
        g.fill(new Ellipse2D.Double(44, 16, 12, 12));
    }

    private static void fill(Graphics2D g, Color color, Shape shape) {
        g.setColor(color);
        g.fill(shape);
    }

    private static Shape shape(double... corners) {
        Path2D shape = new Path2D.Double();
        shape.moveTo(corners[0], corners[1]);
        for (int i = 2; i < corners.length; i += 2) {
            shape.lineTo(corners[i], corners[i + 1]);
        }
        shape.closePath();
        return shape;
    }

    private static Color mixed(int one, int other, double share) {
        int mixed = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            mixed |= (int) ((one >> shift & 0xff) * (1 - share) + (other >> shift & 0xff) * share) << shift;
        }
        return new Color(mixed);
    }

    private MadeUpFaces() {
    }
}
