package com.evefarm.service;

import com.evefarm.util.Http;
import com.evefarm.util.Threads;
import com.evefarm.util.WebService;
import com.formdev.flatlaf.util.UIScale;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.swing.CellRendererPane;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

public final class ItemIconService {

    private static final Logger LOG = Logger.getLogger(ItemIconService.class.getName());
    public static final int RENDER_SIZE = 20;
    private static final int CONCURRENCY = 6;
    private static final int KEPT_IN_MEMORY = 3_000;
    private static final Duration OFFLINE_PAUSE = Duration.ofSeconds(30);
    private static final Duration FAILED_IMAGE_PAUSE = Duration.ofMinutes(10);
    static final Duration FRESH = Duration.ofDays(30);

    public record EveImage(String category, long id, String variation) {

        public static EveImage portrait(long characterId) {
            return new EveImage("characters", characterId, "portrait");
        }

        public static EveImage logo(long corporationOrFactionId) {
            return new EveImage("corporations", corporationOrFactionId, "logo");
        }

        public static EveImage allianceLogo(long allianceId) {
            return new EveImage("alliances", allianceId, "logo");
        }

        public static EveImage item(long typeId) {
            return new EveImage("types", typeId, "icon");
        }

        public static EveImage blueprint(long typeId, boolean copy) {
            return new EveImage("types", typeId, copy ? "bpc" : "bp");
        }

        List<String> paths() {
            return variations().map(name -> "/" + category + "/" + id + "/" + name + "?size=64").toList();
        }

        private Stream<String> variations() {
            return switch (variation) {
                case "icon" -> Stream.of("icon", "bpc", "relic");
                case "bp", "bpc" -> Stream.of(variation, "icon");
                default -> Stream.of(variation);
            };
        }

        String cacheFileName() {
            return category + "-" + id + "-" + variation + ".img";
        }
    }

    private record Picture(EveImage image, int pixels) {
    }

    private final WebService images = new WebService("EVE's image server",
            new Http.Limits(Duration.ofSeconds(15), Duration.ofMinutes(1), 8));
    private final Executor executor = newestFirst();
    private final Executor refresher = Threads.single("item-icon-refresh");
    private final Map<Picture, BufferedImage> pictures = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Picture, BufferedImage> eldest) {
            return size() > KEPT_IN_MEMORY;
        }
    };
    private final Map<Picture, Set<Component>> waiting = new HashMap<>();
    private final Map<EveImage, Instant> retryAt = new HashMap<>();
    private final Path cacheFolder;
    private final String server;
    private volatile Instant offlineUntil = Instant.EPOCH;

    public ItemIconService(Path cacheFolder) {
        this(cacheFolder, "https://images.evetech.net");
    }

    ItemIconService(Path cacheFolder, String server) {
        this.cacheFolder = cacheFolder;
        this.server = server;
    }

    private static Executor newestFirst() {
        LinkedBlockingDeque<Runnable> tasks = new LinkedBlockingDeque<>() {
            @Override
            public boolean offer(Runnable task) {
                return offerFirst(task);
            }
        };
        return new ThreadPoolExecutor(CONCURRENCY, CONCURRENCY, 0, TimeUnit.SECONDS, tasks,
                Threads.named("item-icon-fetch"));
    }

    public Icon liveImage(EveImage image, int size) {
        return shown(image, () -> UIScale.scale(size));
    }

    // for drawings that are enlarged as a whole
    public Icon drawnImage(EveImage image, int size) {
        return shown(image, () -> size);
    }

    private Icon shown(EveImage image, IntSupplier pixels) {
        return new Icon() {
            @Override
            public void paintIcon(Component component, Graphics graphics, int x, int y) {
                if (image == null) {
                    return;
                }
                int size = pixels.getAsInt();
                double scale = graphics instanceof Graphics2D g2 ? g2.getTransform().getScaleX() : 1;
                Picture picture = new Picture(image, Math.max(size, (int) Math.round(size * scale)));
                BufferedImage ready = pictures.get(picture);
                if (ready == null) {
                    request(picture, shownIn(component));
                } else {
                    graphics.drawImage(ready, x, y, size, size, null);
                }
            }

            @Override
            public int getIconWidth() {
                return pixels.getAsInt();
            }

            @Override
            public int getIconHeight() {
                return pixels.getAsInt();
            }
        };
    }

    private static Component shownIn(Component painted) {
        Container cells = painted == null ? null : SwingUtilities.getAncestorOfClass(CellRendererPane.class, painted);
        return cells == null ? painted : cells.getParent();
    }

    private void request(Picture picture, Component shownIn) {
        Instant retry = retryAt.get(picture.image());
        if (retry != null && Instant.now().isBefore(retry)) {
            return;
        }
        Set<Component> components = waiting.get(picture);
        if (components == null) {
            components = new HashSet<>();
            waiting.put(picture, components);
            executor.execute(() -> load(picture));
        }
        if (shownIn != null) {
            components.add(shownIn);
        }
    }

    private void load(Picture picture) {
        BufferedImage ready = null;
        try {
            BufferedImage raw = read(picture.image());
            ready = raw == null ? null : scaled(raw, picture.pixels());
        } finally {
            BufferedImage loaded = ready;
            SwingUtilities.invokeLater(() -> loaded(picture, loaded));
        }
    }

    private void loaded(Picture picture, BufferedImage ready) {
        Set<Component> components = waiting.remove(picture);
        if (ready == null) {
            Instant now = Instant.now();
            retryAt.put(picture.image(), now.isBefore(offlineUntil) ? offlineUntil : now.plus(FAILED_IMAGE_PAUSE));
            return;
        }
        retryAt.remove(picture.image());
        pictures.put(picture, ready);
        components.forEach(Component::repaint);
    }

    private BufferedImage read(EveImage image) {
        Path cacheFile = cacheFolder.resolve(image.cacheFileName());
        BufferedImage saved = saved(cacheFile);
        if (saved == null) {
            return fetched(image, cacheFile);
        }
        if (isOld(cacheFile)) {
            refresher.execute(() -> {
                if (isOld(cacheFile)) {
                    fetched(image, cacheFile);
                }
            });
        }
        return saved;
    }

    private static BufferedImage saved(Path cacheFile) {
        try {
            return Files.exists(cacheFile) ? decoded(Files.readAllBytes(cacheFile)) : null;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Failed to read the cached image " + cacheFile.getFileName(), e);
            return null;
        }
    }

    private static boolean isOld(Path cacheFile) {
        return cacheFile.toFile().lastModified() < Instant.now().minus(FRESH).toEpochMilli();
    }

    private BufferedImage fetched(EveImage image, Path cacheFile) {
        for (String path : image.paths()) {
            byte[] bytes = download(server + path);
            BufferedImage downloaded = bytes == null ? null : decoded(bytes);
            if (downloaded != null) {
                try {
                    writeCache(cacheFile, bytes);
                } catch (IOException e) {
                    LOG.log(Level.WARNING, "Failed to cache the image " + cacheFile.getFileName(), e);
                }
                return downloaded;
            }
        }
        return null;
    }

    private static BufferedImage decoded(byte[] bytes) {
        try {
            return ImageIO.read(new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes)));
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "An image couldn't be read", e);
            return null;
        }
    }

    static void writeCache(Path cacheFile, byte[] bytes) throws IOException {
        Files.createDirectories(cacheFile.getParent());
        Path partial = cacheFile.resolveSibling("." + cacheFile.getFileName() + "." + UUID.randomUUID() + ".partial");
        try {
            Files.write(partial, bytes);
            BackupRestoreService.moveReplacing(partial, cacheFile);
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    byte[] download(String url) {
        if (Instant.now().isBefore(offlineUntil)) {
            return null;
        }
        try {
            HttpResponse<Http.Body> response = images.ask(Http.request(url).GET());
            return Http.isGood(response) ? response.body().bytes() : null;
        } catch (IllegalStateException e) {
            if (e.getCause() instanceof ConnectException) {
                offlineUntil = Instant.now().plus(OFFLINE_PAUSE);
                LOG.warning(e.getMessage() + " (" + e.getCause() + "); not fetching icons for "
                        + OFFLINE_PAUSE.toSeconds() + " seconds");
            } else {
                LOG.log(Level.WARNING, "Failed to fetch " + url, e);
            }
            return null;
        }
    }

    static BufferedImage scaled(BufferedImage raw, int size) {
        BufferedImage current = raw;
        for (int step = raw.getWidth() / 2; step > size; step /= 2) {
            current = drawn(current, step);
        }
        return drawn(current, size);
    }

    private static BufferedImage drawn(BufferedImage image, int size) {
        BufferedImage buffered = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = buffered.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.drawImage(image, 0, 0, size, size, null);
        g2.dispose();
        return buffered;
    }
}
