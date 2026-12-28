package com.evefarm.pictures;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class StandIn implements AutoCloseable {

    private record Request(String method, String target, Map<String, String> headers, String body) {

        static Request read(InputStream in) throws IOException {
            String asked = line(in);
            if (asked == null) {
                return null;
            }
            Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (String line = line(in); line != null && !line.isEmpty(); line = line(in)) {
                headers.put(line.substring(0, line.indexOf(':')), line.substring(line.indexOf(':') + 1).strip());
            }
            byte[] body = in.readNBytes(Integer.parseInt(headers.getOrDefault("Content-Length", "0")));
            String[] words = asked.split(" ");
            return new Request(words[0], words[1], headers, new String(body, StandardCharsets.UTF_8));
        }

        private static String line(InputStream in) throws IOException {
            ByteArrayOutputStream line = new ByteArrayOutputStream();
            int next = in.read();
            if (next < 0) {
                return null;
            }
            for (; next >= 0 && next != '\n'; next = in.read()) {
                line.write(next);
            }
            return line.toString(StandardCharsets.UTF_8).stripTrailing();
        }
    }

    private final ServerSocket door = new ServerSocket(0, 200, InetAddress.getLoopbackAddress());
    private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();
    private final SSLContext identity = SSLContext.getInstance("TLS");
    private final EveAnswers answers;

    StandIn(KeyStore keys, char[] password, EveAnswers answers) throws IOException, GeneralSecurityException {
        this.answers = answers;
        KeyManagerFactory managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(keys, password);
        identity.init(managers.getKeyManagers(), null, null);
        threads.execute(this::watchTheDoor);
    }

    int port() {
        return door.getLocalPort();
    }

    private void watchTheDoor() {
        while (!door.isClosed()) {
            try {
                Socket app = door.accept();
                threads.execute(() -> serve(app));
            } catch (IOException closed) {
                return;
            }
        }
    }

    private void serve(Socket app) {
        try (app) {
            Request wanted = Request.read(app.getInputStream());
            if (wanted == null || !wanted.method().equals("CONNECT")) {
                write(app.getOutputStream(), 403, "text/plain", new byte[0]);
                return;
            }
            app.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            try (SSLSocket inside = (SSLSocket) identity.getSocketFactory().createSocket(app, null, true)) {
                inside.setUseClientMode(false);
                InputStream in = new BufferedInputStream(inside.getInputStream());
                for (Request asked = Request.read(in); asked != null; asked = Request.read(in)) {
                    URI target = URI.create(asked.target());
                    EveAnswers.Answer answer = answers.to(new EveAnswers.Question(asked.headers().get("Host"),
                            target.getPath(), target.getQuery(), asked.body(),
                            asked.headers().get("X-Compatibility-Date")));
                    write(inside.getOutputStream(), answer.status(), answer.type(), answer.body());
                }
            }
        } catch (IOException ignored) {
        }
    }

    private static void write(OutputStream out, int status, String type, byte[] body) throws IOException {
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        DateTimeFormatter date = DateTimeFormatter.RFC_1123_DATE_TIME;
        out.write(String.join("\r\n", "HTTP/1.1 " + status + " Said", "Content-Type: " + type,
                "Content-Length: " + body.length, "Date: " + date.format(now),
                "Expires: " + date.format(now.plusHours(1)), "X-Pages: 1", "", "")
                .getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }

    @Override
    public void close() throws IOException {
        door.close();
        threads.shutdownNow();
    }
}
