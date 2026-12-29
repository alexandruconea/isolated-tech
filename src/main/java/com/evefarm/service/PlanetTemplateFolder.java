package com.evefarm.service;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.util.AppPaths;
import com.evefarm.util.Text;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class PlanetTemplateFolder {

    static final String NAME = "PlanetaryInteractionTemplates";
    static final int LARGEST_FILE = 1_000_000;
    private static final String JSON = ".json";
    private static final String ZIP = ".zip";
    private static final int MOST_TEMPLATES = 5_000;
    private static final int MOST_VISITED = 20_000;
    private static final int DEEPEST = 6;
    private static final int LONGEST_NAME = 120;
    private static final Pattern NOT_IN_A_FILE_NAME = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}]+");
    private static final Pattern RESERVED = Pattern.compile("(?i)(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?");

    public record Stored(String fileName, String json, PlanetTemplate template) {

        public String name() {
            return Text.neverHtml(withoutEnding(fileName));
        }
    }

    public record Found(List<Stored> templates, int others) {
    }

    public record Import(List<Stored> added, List<Stored> changed, int same) {

        public boolean isEmpty() {
            return added.isEmpty() && changed.isEmpty();
        }
    }

    private final SettingsDao settingsDao;

    public PlanetTemplateFolder(SettingsDao settingsDao) {
        this.settingsDao = settingsDao;
    }

    public Optional<Path> find() {
        return AppPaths.configuredPath(settingsDao.getOrDefault(SettingsDao.PLANET_TEMPLATE_DIRECTORY, ""))
                .filter(Files::isDirectory)
                .or(() -> AppPaths.eveDocuments(settingsDao.getOrDefault(SettingsDao.GAMELOG_DIRECTORY, ""))
                        .map(eve -> eve.resolve(NAME)));
    }

    public void choose(Path chosen) {
        Path inside = chosen.resolve(NAME);
        settingsDao.set(SettingsDao.PLANET_TEMPLATE_DIRECTORY,
                (Files.isDirectory(inside) ? inside : chosen).toString());
    }

    public Found list() {
        Gathered gathered = new Gathered();
        files().forEach(gathered::addIfReadable);
        return gathered.found();
    }

    private List<Path> files() {
        Path folder = find().filter(Files::isDirectory).orElse(null);
        if (folder == null) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(PlanetTemplateFolder::isJson).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("The template folder can't be read: " + folder, e);
        }
    }

    public Found read(List<Path> sources) {
        Gathered gathered = new Gathered();
        try {
            for (Path source : sources) {
                if (Files.isDirectory(source)) {
                    gathered.addFolder(source);
                } else if (nameOf(source).toLowerCase(Locale.ROOT).endsWith(ZIP)) {
                    gathered.addZip(source);
                } else {
                    gathered.add(source);
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException(e.getMessage() == null ? "The file is damaged" : e.getMessage(), e);
        }
        return gathered.found();
    }

    public Optional<Stored> read(String json) {
        String text = withoutMark(json).strip();
        return PlanetTemplateFormat.read(text).map(template -> new Stored(
                fileName(template.comment().isBlank() ? "Template" : template.comment()), text, template));
    }

    public Import compare(List<Stored> templates) {
        Map<String, String> known = new LinkedHashMap<>();
        files().forEach(file -> known.put(key(nameOf(file)), nameOf(file)));
        Map<String, String> contents = new LinkedHashMap<>();
        list().templates().forEach(stored -> contents.put(key(stored.fileName()), stored.json()));
        List<Stored> added = new ArrayList<>();
        List<Stored> changed = new ArrayList<>();
        int same = 0;
        for (Stored template : templates) {
            String before = known.get(key(template.fileName()));
            if (before == null) {
                added.add(template);
            } else if (template.json().equals(contents.get(key(before)))) {
                same++;
            } else {
                changed.add(new Stored(before, template.json(), template.template()));
            }
        }
        return new Import(added, changed, same);
    }

    private List<Stored> renamed(List<Stored> templates) {
        List<String> taken = new ArrayList<>(files().stream().map(file -> key(nameOf(file))).toList());
        return templates.stream().map(template -> {
            String free = free(template.fileName(), taken);
            taken.add(key(free));
            return new Stored(free, template.json(), template.template());
        }).toList();
    }

    // never over a file that is there: a taken name gets a number
    public List<Stored> add(List<Stored> templates) {
        List<Stored> renamed = renamed(templates);
        write(renamed);
        return renamed;
    }

    public void write(List<Stored> templates) {
        Path folder = find().orElseThrow(() -> new IllegalStateException("EVE's template folder wasn't found"));
        try {
            Files.createDirectories(folder);
            for (Stored template : templates) {
                Path target = folder.resolve(template.fileName());
                Path half = folder.resolve(template.fileName() + ".part");
                try {
                    Files.writeString(half, template.json());
                    Files.move(half, target, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(half);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("The template folder can't be written: " + folder, e);
        }
    }

    public static Stored stored(PlanetTemplate template, Planet planet) {
        return new Stored(fileName(template.comment()), PlanetTemplateFormat.write(template, planet), template);
    }

    static Stored changed(Stored original, String name, int level, int heads) {
        String json = PlanetTemplateFormat.changed(original.json(), name, level, heads);
        return new Stored(fileName(name), json, PlanetTemplateFormat.read(json).orElseThrow());
    }

    static String fileName(String name) {
        String clean = NOT_IN_A_FILE_NAME.matcher(name).replaceAll(" ").strip();
        String cut = clean.substring(0, Math.min(clean.length(), LONGEST_NAME)).replaceAll("[ .]+$", "");
        return (cut.isEmpty() || RESERVED.matcher(cut).matches() ? "Template " + cut : cut).strip() + JSON;
    }

    private static String free(String fileName, List<String> taken) {
        String name = withoutEnding(fileName);
        String free = fileName;
        for (int number = 2; taken.contains(key(free)); number++) {
            free = name + " (" + number + ")" + JSON;
        }
        return free;
    }

    private static String key(String fileName) {
        return fileName.toLowerCase(Locale.ROOT);
    }

    private static String withoutEnding(String fileName) {
        return isJson(fileName) ? fileName.substring(0, fileName.length() - JSON.length()) : fileName;
    }

    private static String withoutMark(String text) {
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    private static String nameOf(Path file) {
        Path name = file.getFileName();
        return name == null ? "" : name.toString();
    }

    private static boolean isJson(String fileName) {
        return key(fileName).endsWith(JSON);
    }

    private static boolean isJson(Path file) {
        return isJson(nameOf(file)) && Files.isRegularFile(file);
    }

    private static final class Gathered {

        private final Map<String, Stored> templates = new LinkedHashMap<>();
        private int others;

        Found found() {
            return new Found(templates.values().stream()
                    .sorted(Comparator.comparing(Stored::name, String.CASE_INSENSITIVE_ORDER)).toList(), others);
        }

        void add(Path file) throws IOException {
            try (InputStream in = Files.newInputStream(file)) {
                add(nameOf(file), in);
            }
        }

        void addIfReadable(Path file) {
            try {
                add(file);
            } catch (IOException e) {
                others++;
            }
        }

        private void add(String fileName, InputStream in) throws IOException {
            byte[] bytes = in.readNBytes(LARGEST_FILE + 1);
            String json = withoutMark(new String(bytes, StandardCharsets.UTF_8));
            Optional<PlanetTemplate> template = bytes.length > LARGEST_FILE || templates.size() >= MOST_TEMPLATES
                    ? Optional.empty() : PlanetTemplateFormat.read(json);
            if (template.isEmpty()) {
                others++;
                return;
            }
            String name = fileName(withoutEnding(fileName));
            Stored before = templates.get(key(name));
            if (before == null || !before.json().equals(json)) {
                String free = free(name, List.copyOf(templates.keySet()));
                templates.put(key(free), new Stored(free, json, template.get()));
            }
        }

        void addZip(Path file) throws IOException {
            try (ZipFile zip = new ZipFile(file.toFile())) {
                for (ZipEntry entry : zip.stream().limit(MOST_VISITED).toList()) {
                    String name = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
                    if (!entry.isDirectory() && isJson(name) && !name.startsWith("._")) {
                        try (InputStream in = zip.getInputStream(entry)) {
                            add(name, in);
                        }
                    }
                }
            }
        }

        void addFolder(Path folder) throws IOException {
            Files.walkFileTree(folder, EnumSet.noneOf(FileVisitOption.class), DEEPEST, new SimpleFileVisitor<>() {

                private int visited;

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    if (attributes.isRegularFile() && isJson(nameOf(file))) {
                        addIfReadable(file);
                    }
                    return ++visited < MOST_VISITED ? FileVisitResult.CONTINUE : FileVisitResult.TERMINATE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException failure) {
                    return FileVisitResult.CONTINUE;
                }
            });
        }
    }
}
