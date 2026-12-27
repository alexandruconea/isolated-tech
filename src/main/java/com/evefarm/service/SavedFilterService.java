package com.evefarm.service;

import com.evefarm.db.dao.SavedFilterDao;

import java.util.Map;

public final class SavedFilterService {

    private final SavedFilterDao savedFilterDao;

    public SavedFilterService(SavedFilterDao savedFilterDao) {
        this.savedFilterDao = savedFilterDao;
    }

    public Map<String, String> byName(String panelKey) {
        return savedFilterDao.byName(panelKey);
    }

    public void save(String panelKey, String name, String filter) {
        savedFilterDao.save(panelKey, name, filter);
    }
}
