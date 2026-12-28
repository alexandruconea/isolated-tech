package com.evefarm.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppInfoTest {

    @Test
    void versionsCompareNumericallyNotAsText() {
        assertTrue(AppInfo.compareVersions("1.10.0", "1.9.3") > 0);
        assertTrue(AppInfo.compareVersions("1.0.10", "1.0.9") > 0);
        assertTrue(AppInfo.compareVersions("v1.4.0", "1.3.0") > 0);
        assertEquals(0, AppInfo.compareVersions("1.4", "1.4.0"));
        assertTrue(AppInfo.compareVersions("1.4.0", "1.4.1") < 0);
        assertEquals(0, AppInfo.compareVersions("1.4.0-rc1", "1.4.0"));
    }

    @Test
    void theBuildStampsTheVersionFromThePom() {
        assertTrue(AppInfo.version().matches("\\d+\\.\\d+\\.\\d+"), "was: " + AppInfo.version());
        assertTrue(AppInfo.userAgent().startsWith("IsolatedTech/" + AppInfo.version() + " (+https://github.com/"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"README.md", "guide.md"})
    void theTextsLeadToTheProjectTheAppIsUpdatedFrom(String text) throws IOException {
        Set<String> projects = Pattern.compile("[\\w.-]+/isolated-tech\\b(?!\\.gif)")
                .matcher(Files.readString(Path.of(text))).results()
                .map(MatchResult::group).collect(Collectors.toSet());

        assertEquals(Set.of(AppInfo.REPOSITORY), projects);
    }
}
