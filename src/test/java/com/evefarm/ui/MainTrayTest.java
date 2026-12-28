package com.evefarm.ui;

import com.evefarm.tray.LinuxTray;
import com.evefarm.util.LogLines;
import com.evefarm.util.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.ScopedMock;

import javax.swing.JFrame;
import javax.swing.Timer;
import java.awt.AWTException;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowListener;
import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MainTrayTest {

    private final JFrame frame = mock(JFrame.class);
    private final SystemTray tray = mock(SystemTray.class);
    private final List<TrayIcon> inTheTray = new ArrayList<>();
    private final List<ScopedMock> mocks = new ArrayList<>();
    private final List<LinuxTray> linuxTrays = new ArrayList<>();
    private final List<ActionListener> laterRemovals = new ArrayList<>();
    private final List<String> sentOnLinux = new ArrayList<>();
    private MainTray mainTray;
    private WindowListener window;
    private TrayIcon icon;
    private Image picture;
    private PopupMenu menu;
    private BiConsumer<LinuxTray, LinuxTray.Event> linuxClicks;
    private boolean linuxSends = true;
    private int exits;

    private void open(boolean linux) {
        assumeFalse(GraphicsEnvironment.isHeadless());
        runInTheWindow(() -> {
            fake(linux);
            GraphicsConfiguration screen = mock(GraphicsConfiguration.class);
            when(screen.getDefaultTransform()).thenReturn(AffineTransform.getScaleInstance(1.5, 1.5));
            when(frame.getGraphicsConfiguration()).thenReturn(screen);
            when(frame.getOwnedWindows()).thenReturn(new Window[0]);
            when(frame.isVisible()).thenReturn(true);
            mainTray = new MainTray(frame, () -> exits++);
            ArgumentCaptor<WindowListener> listener = ArgumentCaptor.forClass(WindowListener.class);
            verify(frame).addWindowListener(listener.capture());
            window = listener.getValue();
        });
    }

    private void fake(boolean linux) {
        MockedStatic<Platform> platform = mockStatic(Platform.class, CALLS_REAL_METHODS);
        mocks.add(platform);
        platform.when(Platform::isLinux).thenReturn(linux);

        when(tray.getTrayIconSize()).thenReturn(new Dimension(16, 16));
        when(tray.getTrayIcons()).thenAnswer(call -> inTheTray.toArray(TrayIcon[]::new));
        doAnswer(call -> inTheTray.remove(call.<TrayIcon>getArgument(0))).when(tray).remove(any());
        allowIcons();
        MockedStatic<SystemTray> trays = mockStatic(SystemTray.class);
        mocks.add(trays);
        trays.when(SystemTray::isSupported).thenReturn(true);
        trays.when(SystemTray::getSystemTray).thenReturn(tray);
        mocks.add(mockConstruction(TrayIcon.class, (made, how) -> {
            icon = made;
            picture = (Image) how.arguments().getFirst();
            menu = (PopupMenu) how.arguments().getLast();
        }));
        mocks.add(mockConstruction(Timer.class,
                (timer, how) -> laterRemovals.add((ActionListener) how.arguments().getLast())));

        MockedStatic<LinuxTray> linuxTray = mockStatic(LinuxTray.class);
        mocks.add(linuxTray);
        linuxTray.when(() -> LinuxTray.show(any(), any(), any(), any())).thenAnswer(call -> {
            linuxClicks = call.getArgument(3);
            linuxTrays.add(mock(LinuxTray.class));
            return linuxTrays.getLast();
        });
        MockedStatic<LinuxNotifications> notifications = mockStatic(LinuxNotifications.class);
        mocks.add(notifications);
        notifications.when(() -> LinuxNotifications.send(anyString(), anyString())).thenAnswer(call -> {
            sentOnLinux.add(call.getArgument(0) + ": " + call.getArgument(1));
            return linuxSends;
        });
    }

    private void allowIcons() {
        try {
            doAnswer(call -> {
                if (inTheTray.contains(call.<TrayIcon>getArgument(0))) {
                    throw new IllegalArgumentException("adding TrayIcon that is already added");
                }
                return inTheTray.add(call.getArgument(0));
            }).when(tray).add(any());
        } catch (AWTException e) {
            throw new IllegalStateException(e);
        }
    }

    private void refuseIcons() {
        try {
            doThrow(new AWTException("no room")).when(tray).add(any());
        } catch (AWTException e) {
            throw new IllegalStateException(e);
        }
    }

    @AfterEach
    void putBack() {
        runInTheWindow(() -> mocks.forEach(ScopedMock::close));
    }

    private void minimize() {
        runInTheWindow(() -> {
            window.windowIconified(null);
            when(frame.isVisible()).thenReturn(false);
        });
    }

    private void choose(int item) {
        runInTheWindow(() -> menu.getItem(item).getActionListeners()[0]
                .actionPerformed(new ActionEvent(menu, ActionEvent.ACTION_PERFORMED, null)));
    }

    private void verifyRestored() {
        InOrder restored = inOrder(frame);
        restored.verify(frame).setExtendedState(JFrame.MAXIMIZED_BOTH);
        restored.verify(frame).setVisible(true);
        restored.verify(frame).toFront();
    }

    @Test
    void aMinimizedWindowWaitsInTheTrayUntilItIsOpenedAgain() {
        open(false);
        assertEquals(24, picture.getWidth(null), "sharp on a screen at 150%");
        when(frame.getExtendedState()).thenReturn(JFrame.MAXIMIZED_BOTH | JFrame.ICONIFIED);

        minimize();
        assertEquals(List.of(icon), inTheTray);
        verify(frame).setVisible(false);

        choose(0);
        assertEquals(List.of(), inTheTray);
        verifyRestored();
    }

    @Test
    void aClickOnTheIconOpensTheWindowToo() {
        open(false);
        when(frame.getExtendedState()).thenReturn(JFrame.MAXIMIZED_BOTH | JFrame.ICONIFIED);
        minimize();

        ArgumentCaptor<ActionListener> clicked = ArgumentCaptor.forClass(ActionListener.class);
        verify(icon).addActionListener(clicked.capture());
        runInTheWindow(() -> clicked.getValue().actionPerformed(null));

        assertEquals(List.of(), inTheTray);
        verifyRestored();
    }

    @Test
    void theAppCanBeClosedFromTheTray() {
        open(false);
        minimize();

        choose(2);

        assertEquals(1, exits);
    }

    @Test
    void theWindowStaysOnTheTaskbarWhileADialogIsOpenOrTheTrayRefusesIt() {
        open(false);
        Dialog dialog = mock(Dialog.class);
        when(dialog.isVisible()).thenReturn(true);
        when(frame.getOwnedWindows()).thenReturn(new Window[]{dialog});
        minimize();
        assertEquals(List.of(), inTheTray);

        when(dialog.isVisible()).thenReturn(false);
        refuseIcons();
        try (LogLines log = new LogLines(MainTray.class.getName())) {
            minimize();
            assertEquals(List.of("WARNING: Failed to add tray icon - minimizing normally instead"), log.all());
        }
        verify(frame, never()).setVisible(anyBoolean());
    }

    @Test
    void aNotificationNeedsTheIconOnlyForAWhile() {
        open(false);

        notifyUser();
        verify(icon).displayMessage("Industry job ready", "Rifter x10", TrayIcon.MessageType.INFO);
        assertEquals(List.of(icon), inTheTray);

        waitUntilItIsRead();
        assertEquals(List.of(), inTheTray);
    }

    @Test
    void aWindowMinimizedRightAfterANotificationWaitsInTheTrayToo() {
        open(false);
        notifyUser();

        minimize();
        verify(frame).setVisible(false);

        waitUntilItIsRead();
        assertEquals(List.of(icon), inTheTray);

        notifyUser();
        assertEquals(1, laterRemovals.size());
    }

    @Test
    void aNotificationThatCantBeShownIsWrittenInTheLog() {
        open(false);
        refuseIcons();

        try (LogLines log = new LogLines(MainTray.class.getName())) {
            notifyUser();
            assertEquals(List.of("WARNING: Could not show the notification: Rifter x10"), log.all());
        }
        assertEquals(List.of(), laterRemovals);
    }

    @Test
    void onLinuxTheWindowHidesOnlyWhenTheTrayShowsTheIcon() {
        open(true);
        runInTheWindow(() -> window.windowIconified(null));
        verify(frame, never()).setVisible(anyBoolean());

        clickOnLinux(linuxTrays.getFirst(), LinuxTray.Event.SHOWN);
        verify(frame).setVisible(false);

        clickOnLinux(linuxTrays.getFirst(), LinuxTray.Event.LOST);
        verify(frame).setVisible(true);

        clickOnLinux(linuxTrays.getFirst(), LinuxTray.Event.EXIT);
        assertEquals(1, exits);
    }

    @Test
    void onLinuxAnIconThatWasReplacedIsNotListenedTo() {
        open(true);
        runInTheWindow(() -> window.windowIconified(null));
        runInTheWindow(() -> window.windowIconified(null));
        verify(linuxTrays.getFirst()).close();

        clickOnLinux(linuxTrays.getFirst(), LinuxTray.Event.EXIT);
        assertEquals(0, exits);

        clickOnLinux(linuxTrays.getLast(), LinuxTray.Event.OPEN);
        verify(linuxTrays.getLast()).close();
        verify(frame).toFront();
    }

    @Test
    void onLinuxTheIconGoesAwayWhenTheWindowIsBack() {
        open(true);
        runInTheWindow(() -> window.windowIconified(null));

        runInTheWindow(() -> window.windowDeiconified(null));

        verify(linuxTrays.getFirst()).close();
    }

    @Test
    void onLinuxNotificationsGoThroughTheDesktopOrInTheLog() {
        open(true);

        notifyUser();
        assertEquals(List.of("Industry job ready: Rifter x10"), sentOnLinux);

        linuxSends = false;
        try (LogLines log = new LogLines(MainTray.class.getName())) {
            notifyUser();
            assertEquals(List.of("INFO: Industry job ready: Rifter x10"), log.all());
        }
    }

    private void clickOnLinux(LinuxTray from, LinuxTray.Event event) {
        linuxClicks.accept(from, event);
        runInTheWindow(() -> {
        });
    }

    private void waitUntilItIsRead() {
        runInTheWindow(() -> laterRemovals.getFirst().actionPerformed(null));
    }

    private void notifyUser() {
        runInTheWindow(() -> mainTray.showNotification("Industry job ready", "Rifter x10"));
    }
}
