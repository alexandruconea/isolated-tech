package com.evefarm.ui;

import com.evefarm.tray.LinuxTray;
import com.evefarm.util.AppInfo;
import com.evefarm.util.Platform;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.AWTException;
import java.awt.Dialog;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

final class MainTray {

    private static final Logger LOG = Logger.getLogger(MainTray.class.getName());
    private static final int NOTIFICATION_MILLIS = 20_000;

    private final JFrame frame;
    private final Runnable exit;
    private final TrayIcon icon;
    private LinuxTray linuxTray;

    MainTray(JFrame frame, Runnable exit) {
        this.frame = frame;
        this.exit = exit;
        icon = Platform.isLinux() || !SystemTray.isSupported() ? null : icon();
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowDeiconified(WindowEvent e) {
                if (frame.isVisible()) {
                    removeFromLinux();
                }
            }

            @Override
            public void windowIconified(WindowEvent e) {
                if (!hasOpenDialog()) {
                    hideWindow();
                }
            }
        });
    }

    void showNotification(String caption, String text) {
        if (Platform.isLinux() && LinuxNotifications.send(caption, text)) {
            return;
        }
        if (icon == null) {
            LOG.info(caption + ": " + text);
            return;
        }
        boolean addedHere;
        try {
            addedHere = addIcon();
            icon.displayMessage(caption, text, TrayIcon.MessageType.INFO);
        } catch (AWTException e) {
            LOG.log(Level.WARNING, "Could not show the notification: " + text, e);
            return;
        }
        if (addedHere) {
            Timer removal = new Timer(NOTIFICATION_MILLIS, e -> {
                if (frame.isVisible()) {
                    SystemTray.getSystemTray().remove(icon);
                }
            });
            removal.setRepeats(false);
            removal.start();
        }
    }

    void restoreWindow() {
        remove();
        frame.setExtendedState(frame.getExtendedState() & ~JFrame.ICONIFIED);
        frame.setVisible(true);
        frame.toFront();
        frame.requestFocus();
    }

    void remove() {
        removeFromLinux();
        if (icon != null) {
            SystemTray.getSystemTray().remove(icon);
        }
    }

    private TrayIcon icon() {
        PopupMenu popup = new PopupMenu();
        MenuItem openItem = new MenuItem("Open");
        openItem.addActionListener(e -> restoreWindow());
        MenuItem exitItem = new MenuItem("Exit");
        exitItem.addActionListener(e -> exit.run());
        popup.add(openItem);
        popup.addSeparator();
        popup.add(exitItem);

        int size = (int) Math.round(SystemTray.getSystemTray().getTrayIconSize().width
                * frame.getGraphicsConfiguration().getDefaultTransform().getScaleX());
        TrayIcon created = new TrayIcon(AppIcon.ofTray(size), AppInfo.NAME + " " + AppInfo.version(), popup);
        created.setImageAutoSize(true);
        created.addActionListener(e -> restoreWindow());
        return created;
    }

    private boolean addIcon() throws AWTException {
        SystemTray tray = SystemTray.getSystemTray();
        if (List.of(tray.getTrayIcons()).contains(icon)) {
            return false;
        }
        tray.add(icon);
        return true;
    }

    private boolean hasOpenDialog() {
        return Arrays.stream(frame.getOwnedWindows())
                .anyMatch(window -> window instanceof Dialog && window.isVisible());
    }

    private void hideWindow() {
        if (Platform.isLinux()) {
            hideWindowOnLinux();
        }
        if (icon == null) {
            return;
        }
        try {
            addIcon();
            frame.setVisible(false);
        } catch (AWTException e) {
            LOG.log(Level.WARNING, "Failed to add tray icon - minimizing normally instead", e);
        }
    }

    private void hideWindowOnLinux() {
        removeFromLinux();
        linuxTray = LinuxTray.show(AppInfo.NAME, AppInfo.NAME + " " + AppInfo.version(), AppIcon.ofLinuxTray(),
                (tray, event) -> SwingUtilities.invokeLater(() -> onLinuxTray(tray, event)));
    }

    private void onLinuxTray(LinuxTray tray, LinuxTray.Event event) {
        if (tray != linuxTray) {
            return;
        }
        switch (event) {
            case SHOWN -> frame.setVisible(false);
            case LOST -> frame.setVisible(true);
            case OPEN -> restoreWindow();
            case EXIT -> exit.run();
        }
    }

    private void removeFromLinux() {
        if (linuxTray != null) {
            linuxTray.close();
            linuxTray = null;
        }
    }
}
