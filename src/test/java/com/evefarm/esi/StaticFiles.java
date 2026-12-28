package com.evefarm.esi;

import com.evefarm.util.Http;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

public final class StaticFiles {

    private final FuzzworkApi api = mock(FuzzworkApi.class);

    public static StaticFiles of(Map<String, String> files) {
        StaticFiles source = new StaticFiles();
        files.forEach(source::has);
        return source;
    }

    public StaticFiles has(String file, String csv) {
        doReturn(new Http.Body(csv.getBytes(StandardCharsets.UTF_8), false, Http.Limits.USUAL)).when(api)
                .fetchStaticData(file);
        return this;
    }

    public StaticFiles cannotGive(String file) {
        doThrow(new IllegalStateException("offline")).when(api).fetchStaticData(file);
        return this;
    }

    public void wasAskedFor(String file, int times) {
        verify(api, times(times)).fetchStaticData(file);
    }

    public StaticData open() {
        return new StaticData(api);
    }

    public StaticData open(Clock clock) {
        return new StaticData(api, clock);
    }
}
