package com.evefarm.pictures;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import java.util.Map;

final class ThemesPicture {

    private static final int IN_A_ROW = 2;
    private static final int WIDTH = 600;
    private static final int GAP = 24;
    private static final int TITLE = 46;
    private static final double GAMMA = 2.2;
    private static final Color PAPER = new Color(0x08090a);
    private static final Color FRAME = new Color(0x34373a);

    static BufferedImage of(Map<String, BufferedImage> picturesByName) throws IOException {
        List<BufferedImage> pictures = picturesByName.values().stream().map(ThemesPicture::shrunk).toList();
        List<String> names = List.copyOf(picturesByName.keySet());
        int height = pictures.getFirst().getHeight();
        int rows = Math.ceilDiv(pictures.size(), IN_A_ROW);
        BufferedImage all = new BufferedImage(IN_A_ROW * WIDTH + (IN_A_ROW + 1) * GAP,
                rows * (height + TITLE + GAP) + GAP, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = all.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(PAPER);
        g.fillRect(0, 0, all.getWidth(), all.getHeight());
        g.setFont(Letters.font("Bold", 22));
        for (int i = 0; i < pictures.size(); i++) {
            int inThisRow = Math.min(IN_A_ROW, pictures.size() - i / IN_A_ROW * IN_A_ROW);
            int left = (all.getWidth() - inThisRow * WIDTH - (inThisRow - 1) * GAP) / 2;
            int x = left + i % IN_A_ROW * (WIDTH + GAP);
            int y = GAP / 2 + i / IN_A_ROW * (height + TITLE + GAP);
            g.setColor(Color.WHITE);
            g.drawString(names.get(i), x, y + 30);
            g.drawImage(pictures.get(i), x, y + TITLE, null);
            g.setColor(FRAME);
            g.drawRect(x - 1, y + TITLE - 1, WIDTH + 1, height + 1);
        }
        g.dispose();
        return all;
    }

    private static BufferedImage shrunk(BufferedImage picture) {
        double step = (double) picture.getWidth() / WIDTH;
        BufferedImage small = new BufferedImage(WIDTH, (int) (picture.getHeight() / step), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < small.getHeight(); y++) {
            for (int x = 0; x < WIDTH; x++) {
                small.setRGB(x, y, average(picture, x * step, y * step, step));
            }
        }
        return small;
    }

    private static int average(BufferedImage picture, double left, double top, double step) {
        double[] light = new double[3];
        for (int y = (int) top; y < Math.min(picture.getHeight(), top + step); y++) {
            for (int x = (int) left; x < Math.min(picture.getWidth(), left + step); x++) {
                double part = (Math.min(left + step, x + 1) - Math.max(left, x))
                        * (Math.min(top + step, y + 1) - Math.max(top, y));
                int color = picture.getRGB(x, y);
                for (int i = 0; i < light.length; i++) {
                    light[i] += part * Math.pow((color >> 16 - 8 * i & 0xff) / 255.0, GAMMA);
                }
            }
        }
        int average = 0;
        for (double sum : light) {
            average = average << 8 | (int) Math.min(255, Math.round(Math.pow(sum / (step * step), 1 / GAMMA) * 255));
        }
        return average;
    }

    private ThemesPicture() {
    }
}
