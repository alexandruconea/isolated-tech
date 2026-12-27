package com.evefarm.service;

import com.evefarm.db.dao.SettingsDao;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AlertService {

    private static final Logger LOG = Logger.getLogger(AlertService.class.getName());
    private static final String WATCH_USER = "alerts";
    private static final String AGGRO_VOICE_USER = "aggro voice";
    private static final Pattern SHIP = Pattern.compile("\\(([^()]*)\\)\\s*$");

    private final AggroWatchService watch;
    private final SettingsDao settingsDao;
    private final Consumer<String> voice;
    private final List<Consumer<NotificationService.Notification>> listeners = new CopyOnWriteArrayList<>();

    public AlertService(AggroWatchService watch, SettingsDao settingsDao, VoiceService voiceService,
                        IntelService intelService) {
        this(watch, settingsDao, voiceService::say);
        voiceService.setVolume(settingsDao.getInt(SettingsDao.VOICE_VOLUME, 100));
        intelService.addAlertListener(this::onIntel);
    }

    AlertService(AggroWatchService watch, SettingsDao settingsDao, Consumer<String> voice) {
        this.watch = watch;
        this.settingsDao = settingsDao;
        this.voice = voice;
        watch.addListener(this::onAggro);
        watch.addThreatListener(this::onThreat);
    }

    public void addListener(Consumer<NotificationService.Notification> listener) {
        listeners.add(listener);
    }

    public void apply() {
        boolean something = isOn(SettingsDao.ALERT_PLAYER_ATTACK) || isOn(SettingsDao.ALERT_NPC_ATTACK)
                || isOn(SettingsDao.ALERT_DECLOAK);
        boolean somehow = isOn(SettingsDao.ALERT_DESKTOP) || isOn(SettingsDao.ALERT_VOICE);
        watch.want(WATCH_USER, something && somehow);
        watch.want(AGGRO_VOICE_USER, saysAggro());
    }

    public boolean isOn(String key) {
        String byDefault = SettingsDao.ALERT_NPC_ATTACK.equals(key) ? "false" : "true";
        return "true".equals(settingsDao.getOrDefault(key, byDefault));
    }

    public void preview(boolean desktop, boolean spoken) {
        AggroWatchService.Threat sample = new AggroWatchService.Threat("Your character",
                AggroWatchService.Kind.PLAYER_ATTACK, "A Pilot[TEST](Rifter)");
        deliver(notification(sample), spoken(sample), desktop, spoken);
    }

    void onIntel(IntelService.Alert alert) {
        if (isOn(SettingsDao.ALERT_INTEL)) {
            deliver(notification(alert), spoken(alert), isOn(SettingsDao.ALERT_DESKTOP),
                    isOn(SettingsDao.ALERT_VOICE));
        }
    }

    void onAggro(AggroWatchService.Alert alert) {
        if (saysAggro()) {
            voice.accept("Aggro on " + alert.characterName());
        }
    }

    void onThreat(AggroWatchService.Threat threat) {
        if (!isOn(switch (threat.kind()) {
            case PLAYER_ATTACK -> SettingsDao.ALERT_PLAYER_ATTACK;
            case NPC_ATTACK -> SettingsDao.ALERT_NPC_ATTACK;
            case DECLOAK -> SettingsDao.ALERT_DECLOAK;
        })) {
            return;
        }
        boolean alreadySaid = threat.kind() == AggroWatchService.Kind.NPC_ATTACK && saysAggro();
        deliver(notification(threat), spoken(threat), isOn(SettingsDao.ALERT_DESKTOP),
                isOn(SettingsDao.ALERT_VOICE) && !alreadySaid);
    }

    private boolean saysAggro() {
        return "true".equals(settingsDao.getOrDefault(SettingsDao.ABYSS_AGGRO_VOICE, "false"));
    }

    private void deliver(NotificationService.Notification notification, String words, boolean desktop,
                         boolean spoken) {
        if (desktop) {
            for (Consumer<NotificationService.Notification> listener : listeners) {
                try {
                    listener.accept(notification);
                } catch (RuntimeException e) {
                    LOG.log(Level.WARNING, "A combat alert listener failed", e);
                }
            }
        }
        if (spoken) {
            voice.accept(words);
        }
    }

    static NotificationService.Notification notification(IntelService.Alert alert) {
        IntelService.Report report = alert.report();
        return new NotificationService.Notification("Intel: " + away(alert.nearest()),
                alert.system().name() + ": " + report.text() + " (" + report.sender() + ", " + report.channel() + ")");
    }

    static String spoken(IntelService.Alert alert) {
        List<String> ships = alert.report().ships();
        return "Intel: " + (ships.isEmpty() ? "" : ships.getFirst() + ", ") + away(alert.nearest());
    }

    private static String away(IntelService.Nearest nearest) {
        return switch (nearest.jumps()) {
            case 0 -> "hostile in " + nearest.characterName() + "'s system";
            case 1 -> "hostile 1 jump from " + nearest.characterName();
            default -> "hostile " + nearest.jumps() + " jumps from " + nearest.characterName();
        };
    }

    static NotificationService.Notification notification(AggroWatchService.Threat threat) {
        String name = threat.characterName();
        return switch (threat.kind()) {
            case PLAYER_ATTACK -> new NotificationService.Notification(name + " is under attack",
                    "By " + describe(threat.source()));
            case NPC_ATTACK -> new NotificationService.Notification("NPCs are attacking " + name,
                    "By " + describe(threat.source()));
            case DECLOAK -> new NotificationService.Notification(name + " was decloaked",
                    capitalized(threat.source()));
        };
    }

    static String spoken(AggroWatchService.Threat threat) {
        return switch (threat.kind()) {
            case PLAYER_ATTACK -> threat.characterName() + " is under attack";
            case NPC_ATTACK -> "Aggro on " + threat.characterName();
            case DECLOAK -> threat.characterName() + " was decloaked";
        };
    }

    static String describe(String attacker) {
        int ticker = attacker.indexOf('[');
        if (ticker <= 0) {
            return attacker;
        }
        String pilot = attacker.substring(0, ticker).strip();
        Matcher ship = SHIP.matcher(attacker);
        return ship.find() ? pilot + " (" + ship.group(1) + ")" : pilot;
    }

    private static String capitalized(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
