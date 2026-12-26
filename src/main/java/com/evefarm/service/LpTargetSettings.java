package com.evefarm.service;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.LpTargets;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LpTargetSettings {

    private static final Logger LOG = Logger.getLogger(LpTargetSettings.class.getName());
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<TreeMap<Long, Double>> BY_CORPORATION = new TypeReference<>() {
    };

    private final SettingsDao settingsDao;

    public LpTargetSettings(SettingsDao settingsDao) {
        this.settingsDao = settingsDao;
    }

    public LpTargets targets() {
        return new LpTargets(settingsDao.getDouble(SettingsDao.LP_STORE_TARGET_ISK_PER_LP,
                SettingsDao.DEFAULT_LP_STORE_TARGET_ISK_PER_LP), own());
    }

    public Optional<Double> chosen(long corporationId) {
        double target = own().getOrDefault(corporationId,
                settingsDao.getDouble(SettingsDao.LP_STORE_TARGET_ISK_PER_LP, 0));
        return target > 0 ? Optional.of(target) : Optional.empty();
    }

    public void setDefault(double iskPerLp) {
        settingsDao.set(SettingsDao.LP_STORE_TARGET_ISK_PER_LP, String.valueOf(iskPerLp));
    }

    public void set(long corporationId, double iskPerLp) {
        Map<Long, Double> own = own();
        own.put(corporationId, iskPerLp);
        save(own);
    }

    public void remove(long corporationId) {
        Map<Long, Double> own = own();
        if (own.remove(corporationId) != null) {
            save(own);
        }
    }

    private Map<Long, Double> own() {
        String json = settingsDao.get(SettingsDao.LP_STORE_CORPORATION_TARGETS).orElse("");
        if (json.isBlank()) {
            return new TreeMap<>();
        }
        try {
            Map<Long, Double> own = MAPPER.readValue(json, BY_CORPORATION);
            own.values().removeIf(target -> target == null || !Double.isFinite(target) || target < 0);
            return own;
        } catch (JsonProcessingException e) {
            LOG.log(Level.WARNING, "Couldn't read the saved ISK/LP targets", e);
            return new TreeMap<>();
        }
    }

    private void save(Map<Long, Double> own) {
        try {
            settingsDao.set(SettingsDao.LP_STORE_CORPORATION_TARGETS, MAPPER.writeValueAsString(own));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to save the ISK/LP targets", e);
        }
    }
}
