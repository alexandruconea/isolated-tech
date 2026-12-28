package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.model.CharacterClones;
import com.evefarm.model.PriceMode;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarMapFixture;
import com.evefarm.util.Elsewhere;
import com.fasterxml.jackson.core.type.TypeReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static com.evefarm.model.StarMapFixture.JITA;
import static com.evefarm.model.StarMapFixture.PERIMETER;
import static com.evefarm.model.StarMapFixture.system;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

class DaoReadsTest {

    private static final Pattern SAVES = Pattern.compile("(add|clear|create|delete|ignore|insert|link|mark|migrate"
            + "|remove|rename|replace|save|set|unignore|update|upsert)([A-Z]\\w*)?");
    private static final Map<Class<?>, Object> EXAMPLES = Map.of(int.class, 1, Integer.class, 1, long.class, 1L,
            Long.class, 1L, double.class, 1.0, boolean.class, true, String.class, "anything",
            Instant.class, Instant.EPOCH, LocalDate.class, LocalDate.EPOCH, PriceMode.class, PriceMode.SELL_MIN);
    private static final long SOON_NANOS = TimeUnit.SECONDS.toNanos(10);

    private record Read(Object dao, Method method) {

        Object run() throws ReflectiveOperationException {
            return method.invoke(dao, Arrays.stream(method.getGenericParameterTypes()).map(DaoReadsTest::example)
                    .toArray());
        }

        String name() {
            return dao.getClass().getSimpleName() + "." + method.getName();
        }
    }

    @TempDir
    Path directory;

    private Database database;

    @BeforeEach
    void open() {
        database = new Database(directory.resolve("evefarm.db").toString());
        MigrationRunner.run(database);
    }

    @AfterEach
    void close() {
        database.close();
    }

    @Test
    void nothingIsReadOnlyAfterASaveInProgressEnds() throws Exception {
        List<Read> reads = reads();
        assertTrue(reads.size() > 100, reads.size() + " reads found");

        try (ExecutorService background = Executors.newCachedThreadPool()) {
            database.transaction("Failed to save", connection -> {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("INSERT INTO update_cooldown(category, last_refreshed_at) VALUES ('a', 'b')");
                }
                Map<String, Future<?>> running = new LinkedHashMap<>();
                reads.forEach(read -> running.put(read.name(), background.submit(read::run)));
                assertEquals(List.of(), stillWaiting(running));
            });
        }
    }

    @Test
    void aMapReplacedWhileItIsReadDoesNotMixWithTheNewOne() {
        StarMap map = StarMapFixture.newEden();
        StarMapDao dao = new StarMapDao(database);
        dao.replaceAll(map.systems(), List.of(new StarMap.Gate(JITA, PERIMETER)), map.stations());

        StarMap read = readWhile(() -> dao.replaceAll(List.of(system(JITA, "New Jita", 0.9, "Kimotoro", "The Forge",
                0, 0)), List.of(), List.of()), reading -> new StarMapDao(reading).load());

        assertEquals(map.systems().size(), read.systems().size());
        assertEquals(1, read.links().size());
        assertEquals(map.stations().size(), read.stations().size());
        assertEquals(1, dao.load().systems().size(), "the new map is read the next time");
    }

    @Test
    void clonesSavedWhileTheyAreReadDoNotMixWithTheNewOnes() {
        long pilot = 90_000_001L;
        new CharacterDao(database).upsert(pilot, "Pilot", List.of(), "a");
        CharacterCloneDao dao = new CharacterCloneDao(database);
        CharacterClones before = new CharacterClones(pilot, 60_003_760L, null, Instant.EPOCH,
                List.of(new CharacterClones.Clone(7, 60_008_494L, "PvP", List.of(9_899))));
        dao.save(before);

        assertEquals(Optional.of(before), readWhile(
                () -> dao.save(new CharacterClones(pilot, null, null, Instant.EPOCH.plusSeconds(1), List.of())),
                reading -> new CharacterCloneDao(reading).find(pilot)));
    }

    private <T> T readWhile(Runnable save, Function<Database, T> read) {
        Database reading = spy(database);
        AtomicBoolean saved = new AtomicBoolean();
        doAnswer(call -> {
            Object result = call.callRealMethod();
            if (saved.compareAndSet(false, true)) {
                Elsewhere.inTheBackground(Executors.callable(save));
            }
            return result;
        }).when(reading).read(anyString(), any());
        return read.apply(reading);
    }

    private static List<String> stillWaiting(Map<String, Future<?>> running) {
        long limit = System.nanoTime() + SOON_NANOS;
        List<String> waiting = new ArrayList<>();
        running.forEach((name, read) -> {
            try {
                read.get(Math.max(0, limit - System.nanoTime()), TimeUnit.NANOSECONDS);
            } catch (TimeoutException e) {
                waiting.add(name);
            } catch (ExecutionException | InterruptedException e) {
                throw new AssertionError(name, e);
            }
        });
        return waiting;
    }

    private List<Read> reads() throws IOException, ReflectiveOperationException, URISyntaxException {
        List<Read> reads = new ArrayList<>();
        for (Class<?> type : daos()) {
            Object dao = create(type);
            Arrays.stream(type.getDeclaredMethods())
                    .filter(method -> Modifier.isPublic(method.getModifiers()))
                    .filter(method -> !Modifier.isStatic(method.getModifiers()))
                    .filter(method -> !SAVES.matcher(method.getName()).matches())
                    .forEach(method -> reads.add(new Read(dao, method)));
        }
        return reads;
    }

    private static List<Class<?>> daos() throws IOException, ReflectiveOperationException, URISyntaxException {
        Path classes = Path.of(Queries.class.getResource("Queries.class").toURI()).getParent();
        List<Class<?>> daos = new ArrayList<>();
        try (Stream<Path> files = Files.list(classes)) {
            for (String file : files.map(path -> path.getFileName().toString()).sorted().toList()) {
                if (file.endsWith("Dao.class")) {
                    daos.add(Class.forName(Queries.class.getPackageName() + "." + file.replace(".class", "")));
                }
            }
        }
        return daos;
    }

    private Object create(Class<?> dao) throws ReflectiveOperationException {
        Constructor<?> constructor = dao.getConstructors()[0];
        return constructor.newInstance(Arrays.stream(constructor.getParameterTypes())
                .map(type -> type == Database.class ? database : Clock.systemUTC()).toArray());
    }

    private static Object example(Type type) {
        if (!(type instanceof ParameterizedType generic)) {
            return EXAMPLES.get((Class<?>) type);
        }
        if (generic.getRawType() == Class.class) {
            return PriceMode.class;
        }
        if (generic.getRawType() == TypeReference.class) {
            return new TypeReference<String>() {
            };
        }
        Object one = example(generic.getActualTypeArguments()[0]);
        return generic.getRawType() == Set.class ? Set.of(one) : List.of(one);
    }
}
