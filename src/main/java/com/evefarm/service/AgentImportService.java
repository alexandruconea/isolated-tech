package com.evefarm.service;

import com.evefarm.db.dao.AgentDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.StaticData;
import com.evefarm.model.AgentRow;
import com.evefarm.util.CsvTable;
import com.evefarm.util.Threads;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class AgentImportService {

    static final String AGENTS = "agtAgents.csv";
    static final String AGENT_TYPES = "agtAgentTypes.csv";
    static final String DIVISIONS = "crpNPCDivisions.csv";
    static final String NAMES = "invUniqueNames.csv";
    private static final Logger LOG = Logger.getLogger(AgentImportService.class.getName());

    private final StaticData staticData;
    private final AgentDao agentDao;
    private final SettingsDao settingsDao;
    private final List<Runnable> importListeners = new CopyOnWriteArrayList<>();
    private final AtomicBoolean missingImportTried = new AtomicBoolean();

    public AgentImportService(StaticData staticData, AgentDao agentDao, SettingsDao settingsDao) {
        this.staticData = staticData;
        this.agentDao = agentDao;
        this.settingsDao = settingsDao;
    }

    record RawAgent(long agentId, int divisionId, int corporationId, long stationId, int level,
                     int agentTypeId, boolean isLocator) {
    }

    record RawCorporation(String name, Integer factionId) {
    }

    record RawStation(String name, int solarSystemId) {
    }

    record RawSolarSystem(int solarSystemId, String name, Double security, int constellationId, int regionId) {
    }

    public void addImportListener(Runnable listener) {
        importListeners.add(listener);
    }

    public void importInBackgroundIfMissing() {
        if (!missingImportTried.compareAndSet(false, true)) {
            return;
        }
        Threads.start("agent-import", () -> {
            try {
                if (agentDao.isEmpty()) {
                    importAgents();
                }
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Couldn't import the agent list", e);
            }
        });
    }

    public synchronized int importAgents() {
        Map<String, String> files = staticData.files(AGENTS, AGENT_TYPES, DIVISIONS, NAMES,
                StaticData.CORPORATIONS, StaticData.FACTIONS, StaticData.STATIONS, StaticData.SYSTEMS,
                StaticData.CONSTELLATIONS, StaticData.REGIONS);
        List<RawAgent> rawAgents = parseAgents(files.get(AGENTS));
        Map<Integer, String> agentTypes = parseIdNameMap(files.get(AGENT_TYPES), "agentTypeID", "agentType");
        Map<Integer, String> divisions = parseIdNameMap(files.get(DIVISIONS), "divisionID", "divisionName");
        Map<Integer, RawCorporation> corporations = parseCorporations(files.get(StaticData.CORPORATIONS));
        Map<Integer, String> factions = parseIdNameMap(files.get(StaticData.FACTIONS), "factionID", "factionName");
        Map<Long, RawStation> stations = parseStations(files.get(StaticData.STATIONS));
        Map<Integer, RawSolarSystem> solarSystems = parseSolarSystems(files.get(StaticData.SYSTEMS));
        Map<Integer, String> constellations = parseIdNameMap(files.get(StaticData.CONSTELLATIONS),
                "constellationID", "constellationName");
        Map<Integer, String> regions = parseIdNameMap(files.get(StaticData.REGIONS), "regionID", "regionName");

        Set<Long> agentIds = new HashSet<>();
        for (RawAgent agent : rawAgents) {
            agentIds.add(agent.agentId());
        }
        Map<Long, String> agentNames = parseAgentNames(files.get(NAMES), agentIds);

        List<AgentRow> rows = buildAgentRows(rawAgents, agentTypes, divisions, corporations, factions, stations,
                solarSystems, constellations, regions, agentNames);

        agentDao.replaceAll(rows);
        settingsDao.set(SettingsDao.AGENTS_LAST_IMPORTED_AT, Instant.now().toString());
        importListeners.forEach(Runnable::run);
        return rows.size();
    }

    static List<AgentRow> buildAgentRows(List<RawAgent> rawAgents, Map<Integer, String> agentTypes,
            Map<Integer, String> divisions, Map<Integer, RawCorporation> corporations,
            Map<Integer, String> factions, Map<Long, RawStation> stations,
            Map<Integer, RawSolarSystem> solarSystems, Map<Integer, String> constellations,
            Map<Integer, String> regions, Map<Long, String> agentNames) {
        List<AgentRow> rows = new ArrayList<>();
        for (RawAgent agent : rawAgents) {
            String agentName = agentNames.get(agent.agentId());
            if (agentName == null) {
                continue;
            }

            RawCorporation corporation = corporations.get(agent.corporationId());
            String corporationName = corporation == null ? null : corporation.name();
            Integer factionId = corporation == null ? null : corporation.factionId();
            String factionName = factionId == null ? null : factions.get(factionId);

            RawStation station = stations.get(agent.stationId());
            String stationName = station == null ? null : station.name();
            RawSolarSystem solarSystem = station == null ? null : solarSystems.get(station.solarSystemId());
            String solarSystemName = solarSystem == null ? null : solarSystem.name();
            Double security = solarSystem == null ? null : solarSystem.security();
            String constellationName = solarSystem == null ? null : constellations.get(solarSystem.constellationId());
            String regionName = solarSystem == null ? null : regions.get(solarSystem.regionId());

            rows.add(new AgentRow(
                    agent.agentId(),
                    agentName,
                    (long) agent.corporationId(),
                    corporationName,
                    factionId == null ? null : (long) factionId,
                    factionName,
                    divisions.get(agent.divisionId()),
                    agentTypes.get(agent.agentTypeId()),
                    agent.level(),
                    agent.isLocator(),
                    agent.stationId(),
                    stationName,
                    solarSystemName,
                    security,
                    constellationName,
                    regionName,
                    solarSystem == null ? null : (long) solarSystem.solarSystemId(),
                    solarSystem == null ? null : (long) solarSystem.constellationId(),
                    solarSystem == null ? null : (long) solarSystem.regionId()
            ));
        }
        return rows;
    }

    private static Map<Integer, String> parseIdNameMap(String csvText, String idColumn, String nameColumn) {
        CsvTable table = CsvTable.parse(csvText);
        Map<Integer, String> result = new HashMap<>();
        for (List<String> row : table.rows()) {
            Integer id = table.integer(row, idColumn);
            String name = table.text(row, nameColumn);
            if (id != null && name != null) {
                result.put(id, name);
            }
        }
        return result;
    }

    private static List<RawAgent> parseAgents(String csvText) {
        CsvTable table = CsvTable.parse(csvText);
        List<RawAgent> result = new ArrayList<>();
        for (List<String> row : table.rows()) {
            Long agentId = table.number(row, "agentID");
            Integer divisionId = table.integer(row, "divisionID");
            Integer corporationId = table.integer(row, "corporationID");
            Long stationId = table.number(row, "locationID");
            Integer level = table.integer(row, "level");
            Integer agentTypeId = table.integer(row, "agentTypeID");
            if (agentId == null || divisionId == null || corporationId == null || stationId == null
                    || level == null || agentTypeId == null) {
                continue;
            }
            result.add(new RawAgent(agentId, divisionId, corporationId, stationId, level, agentTypeId,
                    "1".equals(table.text(row, "isLocator"))));
        }
        return result;
    }

    private static Map<Integer, RawCorporation> parseCorporations(String csvText) {
        CsvTable table = CsvTable.parse(csvText);
        Map<Integer, RawCorporation> result = new HashMap<>();
        for (List<String> row : table.rows()) {
            Integer corporationId = table.integer(row, "corporationID");
            String name = table.text(row, "corporationName");
            if (corporationId != null && name != null) {
                result.put(corporationId, new RawCorporation(name, table.integer(row, "factionID")));
            }
        }
        return result;
    }

    private static Map<Long, RawStation> parseStations(String csvText) {
        CsvTable table = CsvTable.parse(csvText);
        Map<Long, RawStation> result = new HashMap<>();
        for (List<String> row : table.rows()) {
            Long stationId = table.number(row, "stationID");
            String name = table.text(row, "stationName");
            Integer solarSystemId = table.integer(row, "solarSystemID");
            if (stationId != null && name != null && solarSystemId != null) {
                result.put(stationId, new RawStation(StarMapService.asInEve(name), solarSystemId));
            }
        }
        return result;
    }

    private static Map<Integer, RawSolarSystem> parseSolarSystems(String csvText) {
        CsvTable table = CsvTable.parse(csvText);
        Map<Integer, RawSolarSystem> result = new HashMap<>();
        for (List<String> row : table.rows()) {
            Integer solarSystemId = table.integer(row, "solarSystemID");
            String name = table.text(row, "solarSystemName");
            Integer constellationId = table.integer(row, "constellationID");
            Integer regionId = table.integer(row, "regionID");
            if (solarSystemId != null && name != null && constellationId != null && regionId != null) {
                result.put(solarSystemId, new RawSolarSystem(solarSystemId, name, table.decimal(row, "security"),
                        constellationId, regionId));
            }
        }
        return result;
    }

    private static Map<Long, String> parseAgentNames(String csvText, Set<Long> agentIds) {
        CsvTable table = CsvTable.parse(csvText);
        Map<Long, String> result = new HashMap<>();
        for (List<String> row : table.rows()) {
            Long itemId = table.number(row, "itemID");
            if (itemId == null || !agentIds.contains(itemId)) {
                continue;
            }
            String name = table.text(row, "itemName");
            if (name != null) {
                result.put(itemId, name);
            }
        }
        return result;
    }
}
