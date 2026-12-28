package com.evefarm.pictures;

import com.evefarm.pictures.account.Pilot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

final class IntelLogs {

    static final String CHANNEL = "Harbor Intel";
    private static final List<Pilot> IN_GAME = List.of(Pilot.TOVAN, Pilot.NYX, Pilot.SABLE);
    private static final String[][] SAID = {
            {"2280", "Kara Marshwick", "Hakonen nv"},
            {"1500", "Joss Dahlgrenn", "Nourvukaiken Sabre +2"},
            {"1260", "Kara Marshwick", "Nourvukaiken clr"},
            {"840", "Vell Ossianne", "Kinakka Stratios"},
            {"500", "Ansa Kynemark", "Nikkishina Loki +3 going Sujarento"},
            {"410", "Joss Dahlgrenn", "anyone in Kedama?"},
            {"260", "Brann Varrowe", "Sujarento Loki Sabre +2"},
            {"95", "Ansa Kynemark", "Nagamanen Gila Vagabond"},
            {"40", "Kara Marshwick", "Kedama clr"}};
    private static final DateTimeFormatter IN_NAMES = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter IN_LINES = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss")
            .withZone(ZoneOffset.UTC);

    static void write(Path folder) throws IOException {
        Instant now = Instant.now();
        String started = IN_NAMES.format(now.minusSeconds(3600));
        for (Pilot pilot : IN_GAME) {
            write(folder.resolve("Local_" + started + "_" + pilot.id() + ".txt"), "Local", now,
                    new String[][] {{"1500", "EVE System", "Channel changed to Local : " + pilot.system()}});
        }
        write(folder.resolve(CHANNEL + "_" + started + "_" + IN_GAME.getFirst().id() + ".txt"), CHANNEL, now, SAID);
    }

    private static void write(Path file, String channel, Instant now, String[][] lines) throws IOException {
        StringBuilder log = new StringBuilder("\uFEFF\r\n  Channel Name:    " + channel + "\r\n\r\n");
        for (String[] line : lines) {
            log.append("\uFEFF[ ").append(IN_LINES.format(now.minusSeconds(Long.parseLong(line[0])))).append(" ] ")
                    .append(line[1]).append(" > ").append(line[2]).append("\r\n");
        }
        Files.write(file, log.toString().getBytes(StandardCharsets.UTF_16LE));
    }

    private IntelLogs() {
    }
}
