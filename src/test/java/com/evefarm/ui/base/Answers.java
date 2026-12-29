package com.evefarm.ui.base;

import org.mockito.ScopedMock;
import org.mockito.invocation.InvocationOnMock;

import javax.swing.JOptionPane;
import java.awt.Container;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.mockito.Mockito.mockStatic;

public final class Answers implements AutoCloseable {

    private final List<ScopedMock> mocks = new ArrayList<>();
    private final Deque<Object> next = new LinkedList<>();
    private final List<String> said = new CopyOnWriteArrayList<>();

    public Answers() {
        inTheWindow(() -> {
            mocks.add(mockStatic(JOptionPane.class, this::answer));
            mocks.add(mockStatic(FileChoice.class, this::chosen));
            return null;
        });
    }

    public Answers then(Object... answers) {
        next.addAll(Arrays.asList(answers));
        return this;
    }

    public Answers then(Function<Container, Object> answer) {
        next.add(answer);
        return this;
    }

    public List<String> said() {
        return List.copyOf(said);
    }

    public int left() {
        return next.size();
    }

    @SuppressWarnings("unchecked")
    private Object answer(InvocationOnMock call) throws Throwable {
        String asked = call.getMethod().getName();
        if (!asked.startsWith("show")) {
            return call.callRealMethod();
        }
        Object message = call.getArgument(1);
        said.add(message instanceof Container parts ? String.join("\n", Parts.texts(parts)) : String.valueOf(message));
        if ("showMessageDialog".equals(asked)) {
            return null;
        }
        Object answer = next.removeFirst();
        return answer instanceof Function<?, ?> function
                ? ((Function<Container, Object>) function).apply((Container) message) : answer;
    }

    private Object chosen(InvocationOnMock call) throws Throwable {
        return switch (call.getMethod().getName()) {
            case "ask" -> Optional.ofNullable(next.removeFirst()).filter(Path.class::isInstance);
            case "several" -> next.removeFirst();
            default -> call.callRealMethod();
        };
    }

    @Override
    public void close() {
        inTheWindow(() -> {
            mocks.forEach(ScopedMock::close);
            return null;
        });
    }
}
