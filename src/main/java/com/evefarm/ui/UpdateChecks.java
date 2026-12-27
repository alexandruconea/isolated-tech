package com.evefarm.ui;

import com.evefarm.update.UpdateService;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.update.ReleaseInfo;
import com.evefarm.update.UpdateInstaller;
import com.evefarm.util.AppInfo;
import com.evefarm.util.AppPaths;
import com.evefarm.util.Threads;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

final class UpdateChecks {

    private static final Logger LOG = Logger.getLogger(UpdateChecks.class.getName());
    private static final int FIRST_CHECK_DELAY_MILLIS = 3_000;
    private static final int CHECK_INTERVAL_MILLIS = 24 * 60 * 60 * 1000;

    private enum Check { MENU, STARTUP, DAILY }

    private final JFrame frame;
    private final SettingsDao settingsDao;
    private final UpdateService updateService;
    private final UpdateInstaller updateInstaller;
    private final BiConsumer<String, String> notifier;
    private final Runnable exit;
    private final UpdateNotice notice = new UpdateNotice(this::showAvailableRelease);
    private ReleaseInfo availableRelease;

    UpdateChecks(JFrame frame, SettingsDao settingsDao, UpdateService updateService, UpdateInstaller updateInstaller,
                 BiConsumer<String, String> notifier, Runnable exit) {
        this.frame = frame;
        this.settingsDao = settingsDao;
        this.updateService = updateService;
        this.updateInstaller = updateInstaller;
        this.notifier = notifier;
        this.exit = exit;
    }

    UpdateNotice notice() {
        return notice;
    }

    void start() {
        announceIfJustUpdated();
        Threads.start("update-cleanup", UpdateInstaller::cleanUpAfterUpdate);

        if (!AppInfo.isDevBuild()) {
            Timer startup = new Timer(FIRST_CHECK_DELAY_MILLIS, e -> check(Check.STARTUP));
            startup.setRepeats(false);
            startup.start();
            Timer daily = new Timer(CHECK_INTERVAL_MILLIS, e -> check(Check.DAILY));
            daily.start();
        }
    }

    void checkNow() {
        check(Check.MENU);
    }

    static String updated(String previous, String current) {
        String updated = AppInfo.NAME + " was updated from " + previous + " to " + current + ".";
        return AppInfo.compareVersions(previous, AppInfo.LAST_VERSION_WITH_FORMER_NAME) > 0 ? updated
                : updated + "\n\n" + AppInfo.FORMER_NAME + " is now called " + AppInfo.NAME
                + ". Your characters and all your data are here, as you left them.";
    }

    private void announceIfJustUpdated() {
        String current = AppInfo.version();
        String previous = settingsDao.get(SettingsDao.LAST_RUN_VERSION).orElse(null);
        settingsDao.set(SettingsDao.LAST_RUN_VERSION, current);
        if (previous != null && !AppInfo.isDevBuild() && AppInfo.compareVersions(current, previous) > 0) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(frame, updated(previous, current),
                    "Updated", JOptionPane.INFORMATION_MESSAGE));
        }
        UpdateInstaller.takeUpdateFailure().ifPresent(reason -> SwingUtilities.invokeLater(() ->
                JOptionPane.showMessageDialog(frame,
                        "The last update couldn't be installed, so " + AppInfo.NAME + " is still on version "
                                + current + ".\n\nReason: " + reason
                                + "\n\nYou can try again from Help > Check for Updates. Details are in\n"
                                + AppPaths.appDataDir().resolve("logs").resolve("updater.log"),
                        "Update Failed", JOptionPane.WARNING_MESSAGE)));
    }

    private void check(Check check) {
        boolean userAsked = check == Check.MENU;
        if (!userAsked && !updateService.isAutoCheckEnabled()) {
            return;
        }
        new SwingWorker<Optional<ReleaseInfo>, Void>() {
            @Override
            protected Optional<ReleaseInfo> doInBackground() throws Exception {
                return updateService.findNewerRelease(AppInfo.version());
            }

            @Override
            protected void done() {
                Optional<ReleaseInfo> release;
                try {
                    release = get();
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    LOG.log(Level.INFO, "Update check failed", cause);
                    if (userAsked) {
                        JOptionPane.showMessageDialog(frame, "Couldn't check for updates:\n" + cause.getMessage(),
                                "Check for Updates", JOptionPane.WARNING_MESSAGE);
                    }
                    return;
                }
                if (release.isEmpty()) {
                    if (userAsked) {
                        JOptionPane.showMessageDialog(frame,
                                "You have the latest version (" + AppInfo.version() + ").",
                                "Check for Updates", JOptionPane.INFORMATION_MESSAGE);
                    }
                    return;
                }
                if (!userAsked && updateService.isSkipped(release.get())) {
                    return;
                }
                availableRelease = release.get();
                notice.announce(availableRelease.version());
                if (userAsked || (check == Check.STARTUP && frame.isVisible())) {
                    showAvailableRelease();
                } else if (!frame.isVisible() || (frame.getExtendedState() & JFrame.ICONIFIED) != 0) {
                    notifier.accept(AppInfo.NAME + " " + availableRelease.version() + " is available",
                            "Open " + AppInfo.NAME + " to update.");
                }
            }
        }.execute();
    }

    private void showAvailableRelease() {
        ReleaseInfo release = availableRelease;
        new AppUpdateDialog(frame, updateInstaller, updateService, release, exit).setVisible(true);
        if (updateService.isSkipped(release)) {
            notice.setVisible(false);
        }
    }
}
