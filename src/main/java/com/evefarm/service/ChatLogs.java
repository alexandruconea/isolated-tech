package com.evefarm.service;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ChatLogs {

    static final String LOCAL = "Local";

    record Name(String channel, String session, long characterId) {
    }

    record Message(Instant at, String sender, String text) {
    }

    private static final Pattern FILE_NAME = Pattern.compile("^(.+)_(\\d{8}_\\d{6})_(\\d{1,18})\\.txt$");
    private static final Pattern MESSAGE =
            Pattern.compile("^\\uFEFF?\\[ (\\d{4}\\.\\d{2}\\.\\d{2} \\d{2}:\\d{2}:\\d{2}) \\] (.+?) > (.*)$");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss");

    private ChatLogs() {
    }

    static Optional<Name> name(Path file) {
        Matcher matcher = FILE_NAME.matcher(String.valueOf(file.getFileName()));
        return matcher.matches()
                ? Optional.of(new Name(matcher.group(1), matcher.group(2), Long.parseLong(matcher.group(3))))
                : Optional.empty();
    }

    static Optional<Message> message(String line) {
        Matcher matcher = MESSAGE.matcher(line.stripTrailing());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            Instant at = LocalDateTime.parse(matcher.group(1), TIME).toInstant(ZoneOffset.UTC);
            return Optional.of(new Message(at, matcher.group(2).strip(), matcher.group(3).strip()));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    public static Path folder(Path gameLogDirectory) {
        return gameLogDirectory.resolveSibling("Chatlogs");
    }

    public static TreeSet<String> channels(Path folder) {
        TreeSet<String> channels = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (!Files.isDirectory(folder)) {
            return channels;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.txt")) {
            for (Path file : files) {
                name(file).map(Name::channel).filter(channel -> !LOCAL.equalsIgnoreCase(channel))
                        .ifPresent(channels::add);
            }
        } catch (IOException e) {
            return channels;
        }
        return channels;
    }
}
