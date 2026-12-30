package com.evefarm.ui.scale;

import org.mockito.MockedStatic;
import org.mockito.invocation.InvocationOnMock;

import java.awt.Rectangle;
import java.util.List;
import java.util.concurrent.Callable;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.mockito.Mockito.mockStatic;

// has room for every scale, however small the screen of this computer is
public final class LargeScreen {

    public static <T> T with(Callable<T> work) {
        return inTheWindow(() -> {
            try (MockedStatic<Screens> ignored = mockStatic(Screens.class, LargeScreen::answer)) {
                return work.call();
            }
        });
    }

    private static Object answer(InvocationOnMock call) throws Throwable {
        return switch (call.getMethod().getName()) {
            case "all" -> List.of(new Rectangle(3840, 2160));
            case "of" -> new Rectangle(3840, 2160);
            default -> call.callRealMethod();
        };
    }

    private LargeScreen() {
    }
}
