import com.evefarm.util.CsvTable;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;

public class ExportPlanets {

    private static final String SOURCE = "https://www.fuzzwork.co.uk/dump/latest/csv/";
    private static final Path TARGET = Path.of("src", "main", "resources", "planets");
    private static final Map<Integer, String> LETTERS = Map.of(2016, "B", 13, "G", 12, "I", 2015, "L", 2014, "O",
            2063, "P", 2017, "S", 11, "T");
    private static final String NOT_COLONISABLE = "-";
    private static final int PLANET_GROUP = 7;
    private static final int SHATTERED = 30889;
    private static final long FIRST_WORMHOLE_SYSTEM = 31_000_000L;
    private static final long LAST_WORMHOLE_SYSTEM = 31_999_999L;

    public static void main(String[] args) throws Exception {
        if (!Files.isDirectory(TARGET.getParent())) {
            System.err.println("usage, in the folder of the project: java -cp target/classes "
                    + "packaging/ExportPlanets.java");
            System.exit(2);
        }
        Files.createDirectories(TARGET);
        Map<Long, Map<Integer, String>> planets = planets();
        List<String> lines = planets.entrySet().stream()
                .filter(system -> system.getValue().values().stream().anyMatch(it -> !it.equals(NOT_COLONISABLE)))
                .map(system -> system.getKey() + " " + String.join(" ", system.getValue().values())).toList();
        Set<Long> withPlanets = lines.stream().map(line -> Long.valueOf(line.substring(0, line.indexOf(' '))))
                .collect(Collectors.toSet());
        List<String> wormholes = wormholes(withPlanets);
        Files.writeString(TARGET.resolve("planets.txt"), String.join("\n", lines) + "\n");
        Files.writeString(TARGET.resolve("wormholes.txt"), String.join("\n", wormholes) + "\n");
        System.out.println("Wrote the planets of " + lines.size() + " systems and " + wormholes.size()
                + " wormhole systems");
    }

    private static Map<Long, Map<Integer, String>> planets() throws IOException, InterruptedException {
        Map<Long, Map<Integer, String>> planets = new TreeMap<>();
        Set<Long> shatteredWormholes = new HashSet<>();
        try (BufferedReader reader = read("mapDenormalize.csv")) {
            String header = reader.readLine();
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!line.contains("\"" + PLANET_GROUP + "\"")) {
                    continue;
                }
                CsvTable table = CsvTable.parse(header + "\n" + line);
                List<String> row = table.rows().getFirst();
                if (table.integer(row, "groupID") == PLANET_GROUP) {
                    long system = table.number(row, "solarSystemID");
                    int type = table.integer(row, "typeID");
                    String letter = LETTERS.get(type);
                    long tensOfKilometers = Math.round(table.decimal(row, "radius") / 10_000);
                    planets.computeIfAbsent(system, id -> new TreeMap<>()).put(table.integer(row, "celestialIndex"),
                            letter == null ? NOT_COLONISABLE : letter + tensOfKilometers);
                    if (type == SHATTERED && isWormhole(system)) {
                        shatteredWormholes.add(system);
                    }
                }
            }
        }
        planets.keySet().removeAll(shatteredWormholes);
        planets.forEach((system, numbered) -> {
            if (!numbered.containsKey(1) || !numbered.containsKey(numbered.size())) {
                throw new IllegalStateException("The planets of system " + system + " are not numbered from 1 up");
            }
        });
        return planets;
    }

    private static boolean isWormhole(long system) {
        return system >= FIRST_WORMHOLE_SYSTEM && system <= LAST_WORMHOLE_SYSTEM;
    }

    private static List<String> wormholes(Set<Long> withPlanets) throws IOException, InterruptedException {
        CsvTable constellations = table("mapConstellations.csv");
        Map<Long, String> names = new TreeMap<>();
        constellations.rows().forEach(row -> names.put(constellations.number(row, "constellationID"),
                constellations.text(row, "constellationName")));
        CsvTable systems = table("mapSolarSystems.csv");
        return systems.rows().stream()
                .filter(row -> isWormhole(systems.number(row, "solarSystemID"))
                        && withPlanets.contains(systems.number(row, "solarSystemID")))
                .map(row -> String.join("\t", String.valueOf(systems.number(row, "solarSystemID")),
                        systems.text(row, "solarSystemName"), names.get(systems.number(row, "constellationID"))))
                .sorted()
                .toList();
    }

    private static CsvTable table(String file) throws IOException, InterruptedException {
        try (BufferedReader reader = read(file)) {
            return CsvTable.parse(String.join("\n", reader.lines().toList()));
        }
    }

    private static BufferedReader read(String file) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(SOURCE + file)).header("Accept-Encoding", "gzip")
                .build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<byte[]> response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IOException(file + ": HTTP " + response.statusCode());
            }
            ByteArrayInputStream content = new ByteArrayInputStream(response.body());
            boolean zipped = response.headers().firstValue("Content-Encoding").filter("gzip"::equals).isPresent();
            return new BufferedReader(new InputStreamReader(zipped ? new GZIPInputStream(content) : content,
                    StandardCharsets.UTF_8));
        }
    }
}
