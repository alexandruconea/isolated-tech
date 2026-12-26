package com.evefarm.esi;

import com.evefarm.util.Http;
import org.junit.jupiter.api.Test;

import java.net.http.HttpHeaders;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class KeptAnswersTest {

    private static final HttpHeaders TAGGED = HttpHeaders.of(Map.of("ETag", List.of("\"a\""),
            "Last-Modified", List.of("Sat, 26 Dec 2026 18:00:00 GMT"),
            "Expires", List.of("Sat, 26 Dec 2026 19:00:00 GMT")), (name, value) -> true);

    private final KeptAnswers kept = new KeptAnswers(10_000);

    private void keep(String address, int bytes) {
        kept.keep(address, TAGGED, new Http.Body(new byte[bytes], false, Http.Limits.USUAL));
    }

    private List<String> keptAt(String... addresses) {
        return Stream.of(addresses).filter(address -> kept.at(address) != null).toList();
    }

    @Test
    void theAnswersReadLongestAgoMakeRoomForNewOnes() {
        keep("/a", 3_000);
        keep("/b", 3_000);
        keep("/a", 3_000);
        keep("/c", 3_000);

        assertEquals(List.of("/a", "/c"), keptAt("/a", "/b", "/c"));
    }

    @Test
    void anAnswerThatIsReadManyTimesTakesItsRoomOnce() {
        keep("/a", 3_000);
        for (int i = 0; i < 50; i++) {
            keep("/b", 3_000);
        }

        assertEquals(List.of("/a", "/b"), keptAt("/a", "/b"));
    }

    @Test
    void anAnswerLargerThanAllTheRoomIsNotKept() {
        keep("/a", 20_000);
        keep("/b", 3_000);

        assertEquals(List.of("/b"), keptAt("/a", "/b"));
    }

    @Test
    void anAnswerThatComesWithoutATagReplacesWhatWasKept() {
        keep("/a", 3_000);

        kept.keep("/a", HttpHeaders.of(Map.of(), (name, value) -> true),
                new Http.Body(new byte[10], false, Http.Limits.USUAL));

        assertNull(kept.at("/a"));
    }
}
