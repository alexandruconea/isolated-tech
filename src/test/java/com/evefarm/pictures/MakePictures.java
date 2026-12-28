package com.evefarm.pictures;

import com.evefarm.pictures.account.MadeUpAccount;
import com.evefarm.util.Platform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

@EnabledIfSystemProperty(named = "test", matches = "MakePictures.*")
class MakePictures {

    static final Path FOLDER = Path.of("docs", "images");
    private static final String FILM_FILE = "isolated-tech.gif";
    private static final String THEMES_FILE = "themes.png";
    private static final int AT_ONCE = 6;
    private static final int GUIDES_AT_ONCE = 6;
    private static final int FILMS_AT_ONCE = 3;
    private static final String DENK = "denk";
    private static final Map<String, String> THEMES = themes();
    private static final List<String> FILM = List.of(
            "values        | Values        | What all your characters own, in one number          | 240",
            "tracker       | Tracker       | Your net worth, day by day                           | 220",
            "market        | Market        | Every order, as in the market window of the game     | 220",
            "price-history | Price History | What an item was sold for, day by day                | 220",
            "lp-offers     | LP Store      | What your loyalty points are worth in every offer    | 220",
            "abyss         | Abyss         | Your runs, timed, with their loot and ISK per hour   | 220",
            "map           | Map           | New Eden, with your characters, Thera and Turnur     | 220",
            "map-route     | Route         | The way by stargate, or by jump drive                | 220",
            "what-to-build | Industry      | Which blueprint is worth building, by ISK per hour   | 220",
            "colonies      | Planets       | What your colonies make and when they need you       | 220",
            "schematics    | Schematics    | What every planetary product is made from            | 220",
            "what-to-mine  | Mining        | What every ore is worth, refined and raw             | 220",
            "skills        | Skills        | Training plans, with the day each skill is done      | 220",
            "new-eden      | Themes        | New Eden, with the look and the icons of the game    | 200",
            "system        | Themes        | Light, in the style of Windows 11                    | 170",
            "adwaita       | Themes        | Adwaita, the dark look of GNOME apps                 | 170");

    private record Job(Sitting sitting, String theme, List<String> names) {
    }

    private final Workshop workshop = new Workshop(Path.of("target", "pictures"));
    private final PublicFiles files = new PublicFiles(workshop.file("public"));
    private final MarketPrices prices = new MarketPrices(files);
    private final EveAnswers answers = new EveAnswers(files, prices);

    MakePictures() throws IOException {
    }

    private static Map<String, String> themes() {
        Map<String, String> themes = new LinkedHashMap<>();
        themes.put("system", "Light");
        themes.put("flatlaf-dark", "Dark");
        themes.put("eve", "EVE");
        themes.put("new-eden", "New Eden");
        themes.put("adwaita", "Adwaita");
        themes.put(DENK, "Denk");
        if (Platform.isWindows()) {
            themes.put("windows-classic", "Windows Classic");
        }
        return themes;
    }

    static Set<String> names() {
        Set<String> names = new TreeSet<>(List.of(FILM_FILE, THEMES_FILE));
        shownAlone().forEach((name, sitting) -> names.add(name + ".png"));
        return names;
    }

    private static Map<String, Sitting> shownAlone() {
        Map<String, Sitting> pictures = new LinkedHashMap<>();
        for (Sitting sitting : List.of(Sitting.GUIDE, Sitting.INTEL, Sitting.WINDOWS)) {
            sitting.names().forEach(name -> pictures.put(name, sitting));
        }
        return pictures;
    }

    @Test
    void makeEveryPicture() throws Exception {
        try (StandIn eve = workshop.standIn(answers)) {
            Path account = workshop.file("account.db");
            MadeUpAccount.write(catalogs(eve), account, files, prices);
            photograph(eve, account);
        }
        answers.withoutAnswer().forEach(address -> System.out.println("Nobody answered " + address));
        Files.createDirectories(FOLDER);
        shownAlone().entrySet().parallelStream().forEach(picture ->
                keep(photo(picture.getValue(), DENK, picture.getKey()), picture.getKey() + ".png"));
        Map<String, BufferedImage> themes = new LinkedHashMap<>();
        THEMES.forEach((theme, name) -> themes.put(name, themed(theme)));
        keep(ThemesPicture.of(themes), THEMES_FILE);
        List<MovingPicture.Frame> film = new ArrayList<>();
        for (String line : FILM) {
            String[] words = line.split("\\s*\\|\\s*");
            film.add(new MovingPicture.Frame(THEMES.containsKey(words[0]) ? themed(words[0])
                    : photo(Sitting.GIF, DENK, words[0]), words[1], words[2], Integer.parseInt(words[3])));
        }
        MovingPicture.write(film, FOLDER.resolve(FILM_FILE));
    }

    private Path catalogs(StandIn eve) throws IOException, InterruptedException, SQLException {
        Path kept = workshop.file("catalogs.db");
        if (!PublicFiles.isFresh(kept)) {
            tell(workshop.run("catalogs", Catalogs.class, 1, eve));
            Files.deleteIfExists(kept);
            try (Connection catalogs = DriverManager.getConnection("jdbc:sqlite:"
                    + workshop.file("homes/catalogs/.evefarm/evefarm.db"));
                 Statement copy = catalogs.createStatement()) {
                copy.execute("VACUUM INTO '" + kept.toString().replace("'", "''") + "'");
            }
        }
        return kept;
    }

    private void photograph(StandIn eve, Path account) throws Exception {
        workshop.emptyFolder("albums");
        List<Job> jobs = new ArrayList<>();
        spread(Sitting.GUIDE, GUIDES_AT_ONCE).forEach(names -> jobs.add(new Job(Sitting.GUIDE, DENK, names)));
        spread(Sitting.GIF, FILMS_AT_ONCE).forEach(names -> jobs.add(new Job(Sitting.GIF, DENK, names)));
        jobs.add(new Job(Sitting.INTEL, DENK, Sitting.INTEL.names()));
        jobs.add(new Job(Sitting.WINDOWS, DENK, Sitting.WINDOWS.names()));
        THEMES.keySet().forEach(theme -> jobs.add(new Job(Sitting.THEMES, theme, Sitting.THEMES.names())));
        try (ExecutorService photographers = Executors.newFixedThreadPool(AT_ONCE)) {
            List<Future<List<String>>> said = IntStream.range(0, jobs.size()).mapToObj(i ->
                    photographers.submit(() -> photograph(eve, account, jobs.get(i), i))).toList();
            for (Future<List<String>> each : said) {
                tell(each.get());
            }
        }
    }

    private List<String> photograph(StandIn eve, Path account, Job job, int number) throws Exception {
        List<String> arguments = new ArrayList<>(List.of(job.sitting().name(), account.toString(),
                album(job.sitting(), job.theme()).toString(), job.theme()));
        arguments.addAll(job.names());
        return workshop.run(job.sitting().name().toLowerCase() + "-" + number, Photographer.class,
                job.sitting().scale(), eve, arguments.toArray(String[]::new));
    }

    private static List<List<String>> spread(Sitting sitting, int photographers) {
        List<List<Scene>> spread = IntStream.range(0, photographers).<List<Scene>>mapToObj(i -> new ArrayList<>())
                .toList();
        for (Scene scene : sitting.scenes()) {
            spread.stream().filter(scenes -> scenes.stream().noneMatch(other -> other.page().equals(scene.page())))
                    .min(Comparator.comparingInt(Collection::size)).orElseThrow().add(scene);
        }
        return spread.stream().map(scenes -> scenes.stream().map(Scene::name).toList()).toList();
    }

    private Path album(Sitting sitting, String theme) {
        return workshop.file("albums").resolve(sitting.name().toLowerCase() + "-" + theme);
    }

    private BufferedImage photo(Sitting sitting, String theme, String name) {
        try {
            return ImageIO.read(album(sitting, theme).resolve(name + ".png").toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private BufferedImage themed(String theme) {
        return photo(Sitting.THEMES, theme, Sitting.THEMES.names().getFirst());
    }

    private static void keep(BufferedImage picture, String name) {
        try {
            SmallPng.write(picture, FOLDER.resolve(name));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void tell(List<String> said) {
        said.stream().filter(line -> line.startsWith(Workshop.PROBLEM) || line.startsWith("WARNING")
                || line.startsWith("SEVERE")).distinct().forEach(System.out::println);
    }
}
