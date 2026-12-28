package com.evefarm.pictures;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PicturesTest {

    private static final Pattern SHOWN = Pattern.compile("docs/images/([\\w.-]+)");

    @Test
    void everyPictureOfTheReadmeAndOfTheGuideIsKeptAndCanBeMadeAgain() throws IOException {
        Set<String> shown = new TreeSet<>();
        for (String text : List.of("README.md", "guide.md")) {
            SHOWN.matcher(Files.readString(Path.of(text))).results().forEach(found -> shown.add(found.group(1)));
        }

        assertEquals(MakePictures.names(), shown);
        try (Stream<Path> kept = Files.list(MakePictures.FOLDER)) {
            assertEquals(shown, kept.map(file -> file.getFileName().toString())
                    .filter(name -> name.matches(".*\\.(png|gif)")).collect(Collectors.toCollection(TreeSet::new)));
        }
    }
}
