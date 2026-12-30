package com.evefarm.pictures;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class Workshop {

    interface Work {
        void run() throws Exception;
    }

    static final String FOLDER = "pictures.workshop";
    static final String PROBLEM = "PROBLEM: ";
    private static final String PASSWORD = "only-for-this-computer";
    private static final String PEER = "eve";
    private static final int MINUTES = 15;
    private static final List<String> SERVERS = List.of("esi.evetech.net", "sde.evetech.net",
            "images.evetech.net", "login.eveonline.com", "market.fuzzwork.co.uk", "www.fuzzwork.co.uk",
            "api.eve-scout.com", "static.adam4eve.eu", "janice.e-351.com", "api.github.com");

    private final Path folder;
    private final Path identity;
    private final Path trusted;

    Workshop(Path folder) throws IOException {
        this.folder = Files.createDirectories(folder).toRealPath();
        this.identity = this.folder.resolve("eve.p12");
        this.trusted = this.folder.resolve("trusted.p12");
    }

    static void work(Work work) {
        try {
            String workshop = System.getProperty(FOLDER);
            if (workshop == null || !Path.of(System.getProperty("user.home")).startsWith(workshop)) {
                throw new IllegalStateException("The pictures are made only with a home of their own");
            }
            work.run();
            System.out.flush();
            Runtime.getRuntime().halt(0);
        } catch (Exception | Error e) {
            e.printStackTrace(System.out);
            System.out.flush();
            Runtime.getRuntime().halt(1);
        }
    }

    static void problem(String what) {
        System.out.println(PROBLEM + what);
    }

    Path file(String name) {
        return folder.resolve(name);
    }

    Path emptyFolder(String name) throws IOException {
        Path emptied = folder.resolve(name);
        if (Files.exists(emptied)) {
            Files.walkFileTree(emptied, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path left, IOException problem) throws IOException {
                    Files.delete(left);
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        return Files.createDirectories(emptied);
    }

    StandIn standIn(EveAnswers answers) throws IOException, GeneralSecurityException, InterruptedException {
        char[] password = PASSWORD.toCharArray();
        if (!Files.exists(identity) || !Files.exists(trusted)) {
            Files.deleteIfExists(identity);
            run(folder.resolve("keytool.log"), List.of(tool("keytool"), "-genkeypair", "-alias", PEER, "-keyalg", "RSA",
                    "-keysize", "2048", "-validity", "3650", "-dname", "CN=Pictures", "-ext", "san="
                            + SERVERS.stream().map(server -> "dns:" + server).collect(Collectors.joining(",")),
                    "-storetype", "PKCS12", "-keystore", identity.toString(), "-storepass", PASSWORD));
            KeyStore known = KeyStore.getInstance("PKCS12");
            known.load(null, null);
            known.setCertificateEntry(PEER, read(identity, password).getCertificate(PEER));
            try (OutputStream out = Files.newOutputStream(trusted)) {
                known.store(out, password);
            }
        }
        return new StandIn(read(identity, password), password, answers);
    }

    private static KeyStore read(Path file, char[] password) throws IOException, GeneralSecurityException {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(file)) {
            store.load(in, password);
        }
        return store;
    }

    List<String> run(String name, Class<?> program, double scale, StandIn eve, String... arguments)
            throws IOException, InterruptedException {
        Path home = emptyFolder("homes/" + name);
        List<String> command = new ArrayList<>(List.of(tool("java"), "--enable-native-access=ALL-UNNAMED",
                "-D" + FOLDER + "=" + folder, "-Duser.home=" + home, "-Djava.io.tmpdir=" + home,
                "-Djava.util.logging.SimpleFormatter.format=%4$s %2$s %5$s%6$s%n", "-Dsun.java2d.uiScale=" + scale,
                "-Dhttp.nonProxyHosts=", "-Djavax.net.ssl.trustStore=" + trusted,
                "-Djavax.net.ssl.trustStoreType=PKCS12", "-Djavax.net.ssl.trustStorePassword=" + PASSWORD));
        for (String kind : List.of("http", "https")) {
            command.add("-D" + kind + ".proxyHost=127.0.0.1");
            command.add("-D" + kind + ".proxyPort=" + eve.port());
        }
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), program.getName()));
        command.addAll(List.of(arguments));
        return run(Files.createDirectories(folder.resolve("logs")).resolve(name + ".log"), command);
    }

    private static List<String> run(Path log, List<String> command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!process.waitFor(MINUTES, TimeUnit.MINUTES)) {
            process.destroyForcibly().waitFor();
            throw new IOException("Still not ready after " + MINUTES + " minutes. See " + log);
        }
        try (Stream<String> lines = Files.lines(log)) {
            List<String> said = lines.toList();
            if (process.exitValue() != 0) {
                throw new IOException(String.join("\n", said.subList(Math.max(0, said.size() - 30), said.size()))
                        + "\nThe rest is in " + log);
            }
            return said;
        }
    }

    private static String tool(String name) {
        return Path.of(System.getProperty("java.home"), "bin", name).toString();
    }
}
