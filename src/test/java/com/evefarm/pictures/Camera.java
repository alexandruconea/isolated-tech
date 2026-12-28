package com.evefarm.pictures;

import javax.swing.JRootPane;
import javax.swing.RepaintManager;
import java.awt.Graphics2D;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;

final class Camera {

    private static final Duration PATIENCE = Duration.ofSeconds(8);
    private static final int GLANCE_MILLIS = 60;
    private static final int GLANCES_AT_REST = 4;

    static BufferedImage picture(JRootPane shown, String name) {
        Instant end = Instant.now().plus(PATIENCE);
        BufferedImage last = null;
        int atRest = 0;
        while (Instant.now().isBefore(end)) {
            sleep();
            runInTheWindow(() -> {
            });
            if (working().isPresent() || Toolkit.getDefaultToolkit().getSystemEventQueue().peekEvent() != null) {
                atRest = 0;
            } else if (++atRest >= GLANCES_AT_REST) {
                BufferedImage now = inTheWindow(() -> painted(shown));
                if (last != null && Arrays.equals(points(last), points(now))) {
                    return now;
                }
                last = now;
            }
        }
        Workshop.problem(name + " never rests: " + working().orElse("it keeps changing"));
        return inTheWindow(() -> painted(shown));
    }

    private static void sleep() {
        try {
            Thread.sleep(GLANCE_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static Optional<String> working() {
        return Thread.getAllStackTraces().entrySet().stream()
                .filter(thread -> !thread.getKey().getName().startsWith("AWT-")
                        && thread.getKey() != Thread.currentThread())
                .filter(thread -> Arrays.stream(thread.getValue())
                        .anyMatch(call -> call.getClassName().startsWith("com.evefarm.")))
                .map(Map.Entry::getKey).map(Thread::getName).findFirst();
    }

    private static BufferedImage painted(JRootPane shown) {
        double scale = shown.getGraphicsConfiguration().getDefaultTransform().getScaleX();
        BufferedImage picture = new BufferedImage((int) Math.round(shown.getWidth() * scale),
                (int) Math.round(shown.getHeight() * scale), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        g.scale(scale, scale);
        RepaintManager painting = RepaintManager.currentManager(shown);
        painting.setDoubleBufferingEnabled(false);
        shown.paint(g);
        painting.setDoubleBufferingEnabled(true);
        g.dispose();
        return picture;
    }

    private static int[] points(BufferedImage picture) {
        return ((DataBufferInt) picture.getRaster().getDataBuffer()).getData();
    }

    private Camera() {
    }
}
