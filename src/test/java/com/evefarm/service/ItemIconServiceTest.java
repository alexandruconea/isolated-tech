package com.evefarm.service;

import com.evefarm.service.ItemIconService.EveImage;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemIconServiceTest {

    @TempDir
    Path folder;

    @Test
    void aCachedIconReplacesTheOldOneAndLeavesNoPartialFile() throws IOException {
        Path icon = folder.resolve("icon-cache").resolve("34.png");
        ItemIconService.writeCache(icon, new byte[]{1, 2, 3});

        ItemIconService.writeCache(icon, new byte[]{4, 5});

        assertArrayEquals(new byte[]{4, 5}, Files.readAllBytes(icon));
        try (var files = Files.list(icon.getParent())) {
            assertEquals(List.of(icon), files.toList());
        }
    }

    @Test
    void aBlueprintOrARelicHasAnotherPictureThanAnOrdinaryItem() {
        assertEquals(List.of("icon", "bpc", "relic"), variations(EveImage.item(30752)));
        assertEquals(List.of("bp", "icon"), variations(EveImage.blueprint(691, false)));
        assertEquals(List.of("bpc", "icon"), variations(EveImage.blueprint(691, true)));
        assertEquals(List.of("portrait"), variations(EveImage.portrait(2124165849L)));
    }

    private static List<String> variations(EveImage image) {
        return image.paths().stream()
                .map(path -> path.substring(path.lastIndexOf('/') + 1, path.indexOf('?')))
                .toList();
    }

    @Test
    void aPictureIsReadWhenItIsFirstDrawnAndThenShownWhereverItWasMissing() throws Exception {
        ItemIconService.writeCache(folder.resolve(EveImage.item(34).cacheFileName()), picture(Color.RED));
        Icon icon = new ItemIconService(folder).liveImage(EveImage.item(34), 20);
        CountDownLatch repainted = new CountDownLatch(2);

        assertEquals(20, icon.getIconWidth());
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(0, drawn(icon, repaints(repainted)).getRGB(10, 10), "nothing to draw yet");
            drawn(icon, repaints(repainted));
        });

        assertTrue(repainted.await(10, TimeUnit.SECONDS), "both places are drawn again");
        SwingUtilities.invokeAndWait(() ->
                assertEquals(Color.RED.getRGB(), drawn(icon, null).getRGB(10, 10)));
    }

    @Test
    void aPictureSavedLongAgoIsShownAndFetchedAgainForTheNextTime() throws Exception {
        Path tritanium = saveRed(EveImage.item(34), ItemIconService.FRESH.plusDays(1));
        Path pyerite = saveRed(EveImage.item(35), ItemIconService.FRESH.minusDays(1));
        byte[] blue = picture(Color.BLUE);
        List<String> asked = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            asked.add(exchange.getRequestURI().toString());
            exchange.sendResponseHeaders(200, blue.length);
            exchange.getResponseBody().write(blue);
            exchange.close();
        });
        server.start();
        try {
            String address = "http://127.0.0.1:" + server.getAddress().getPort();
            ItemIconService icons = new ItemIconService(folder, address);
            assertEquals(Color.RED, shown(icons, EveImage.item(35)));
            assertEquals(Color.RED, shown(icons, EveImage.item(34)));
            Instant deadline = Instant.now().plusSeconds(10);
            while (isOld(tritanium) && Instant.now().isBefore(deadline)) {
                Thread.sleep(5);
            }
            assertEquals(Color.BLUE, shown(new ItemIconService(folder, address), EveImage.item(34)));
        } finally {
            server.stop(0);
        }
        assertEquals(List.of("/types/34/icon?size=64"), asked);
        assertArrayEquals(picture(Color.RED), Files.readAllBytes(pyerite));
    }

    private static boolean isOld(Path file) {
        return file.toFile().lastModified() < Instant.now().minus(ItemIconService.FRESH).toEpochMilli();
    }

    private Path saveRed(EveImage image, Duration age) throws IOException {
        Path file = folder.resolve(image.cacheFileName());
        ItemIconService.writeCache(file, picture(Color.RED));
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().minus(age)));
        return file;
    }

    private static Color shown(ItemIconService icons, EveImage image) throws Exception {
        Icon icon = icons.liveImage(image, 20);
        CountDownLatch repainted = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> drawn(icon, repaints(repainted)));
        assertTrue(repainted.await(10, TimeUnit.SECONDS));
        int[] color = new int[1];
        SwingUtilities.invokeAndWait(() -> color[0] = drawn(icon, null).getRGB(10, 10));
        return new Color(color[0]);
    }

    private static byte[] picture(Color color) throws IOException {
        BufferedImage picture = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2 = picture.createGraphics();
        g2.setColor(color);
        g2.fillRect(0, 0, 64, 64);
        g2.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(picture, "png", bytes);
        return bytes.toByteArray();
    }

    private static JComponent repaints(CountDownLatch latch) {
        return new JComponent() {
            @Override
            public void repaint() {
                latch.countDown();
            }
        };
    }

    private static BufferedImage drawn(Icon icon, Component component) {
        BufferedImage screen = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = screen.createGraphics();
        g2.scale(2, 2);
        icon.paintIcon(component, g2, 0, 0);
        g2.dispose();
        return screen;
    }

    @Test
    void withoutAConnectionIconsAreNotFetchedOverAndOver() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }
        List<LogRecord> warnings = new CopyOnWriteArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord logRecord) {
                warnings.add(logRecord);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Logger log = Logger.getLogger(ItemIconService.class.getName());
        log.addHandler(handler);
        try {
            ItemIconService icons = new ItemIconService(folder);
            assertNull(icons.download("http://127.0.0.1:" + closedPort + "/types/34/icon"));
            assertNull(icons.download("http://127.0.0.1:" + closedPort + "/types/35/icon"));
        } finally {
            log.removeHandler(handler);
        }

        assertEquals(1, warnings.size(), "one warning, then a pause");
    }
}
