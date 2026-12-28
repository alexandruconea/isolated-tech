package com.evefarm.service;

import com.evefarm.db.dao.AgentDao;
import com.evefarm.model.AgentRow;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public final class AgentService {

    private final AgentDao agentDao;

    public AgentService(AgentDao agentDao) {
        this.agentDao = agentDao;
    }

    public List<AgentRow> all() {
        return agentDao.listAll();
    }

    public Optional<AgentRow> find(long agentId) {
        return agentDao.find(agentId);
    }

    public Optional<List<AgentRow>> atStations(Collection<Long> stationIds) {
        return agentDao.isEmpty() ? Optional.empty() : Optional.of(agentDao.atStations(stationIds));
    }

    public boolean hasAgentsWithoutLocationIds() {
        return agentDao.hasAgentsWithoutLocationIds();
    }
}
