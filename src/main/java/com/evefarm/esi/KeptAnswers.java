package com.evefarm.esi;

import com.evefarm.util.Http;

import java.net.http.HttpHeaders;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

final class KeptAnswers {

    private static final Duration LONGEST_REFRESH = Duration.ofHours(6);
    private static final int BYTES_FOR_THE_ENTRY = 500;

    record Kept(String tag, Http.Body body) {

        private long bytes() {
            return BYTES_FOR_THE_ENTRY + body.sent().length;
        }
    }

    private final Map<String, Kept> byAddress = new LinkedHashMap<>();
    private final long mostBytes;
    private long bytes;

    KeptAnswers(long mostBytes) {
        this.mostBytes = mostBytes;
    }

    synchronized Kept at(String address) {
        return byAddress.get(address);
    }

    synchronized void keep(String address, HttpHeaders headers, Http.Body body) {
        Kept before = byAddress.remove(address);
        bytes -= before == null ? 0 : before.bytes();
        String tag = headers.firstValue("ETag").orElse(null);
        if (tag == null || !isRefreshedDuringTheDay(headers)) {
            return;
        }
        Kept latest = new Kept(tag, body);
        byAddress.put(address, latest);
        bytes += latest.bytes();
        for (Iterator<Kept> oldest = byAddress.values().iterator(); bytes > mostBytes; oldest.remove()) {
            bytes -= oldest.next().bytes();
        }
    }

    private static boolean isRefreshedDuringTheDay(HttpHeaders headers) {
        Instant refreshed = EsiHttpClient.httpDate(headers.firstValue("Last-Modified"));
        Instant expires = EsiHttpClient.httpDate(headers.firstValue("Expires"));
        return refreshed != null && expires != null
                && Duration.between(refreshed, expires).compareTo(LONGEST_REFRESH) <= 0;
    }
}
