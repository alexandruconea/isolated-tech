package com.evefarm.service;

import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.CommandCenter;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import com.evefarm.model.PlanetPin;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetType;
import com.evefarm.model.StarMap;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlanner.Area;
import com.evefarm.service.PlanetPlanner.Market;
import com.evefarm.service.PlanetPlanner.Terms;
import com.evefarm.util.RomanNumerals;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.stream.Stream;

public final class PlanetPlanService {

    public static final int INTERPLANETARY_CONSOLIDATION = 2495;
    public static final int COMMAND_CENTER_UPGRADES = 2505;
    static final int CUSTOMS_CODE_EXPERTISE = 33467;
    private static final Logger LOG = Logger.getLogger(PlanetPlanService.class.getName());
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final double SECONDS_PER_HOUR = 3_600;
    private static final Map<Space, Double> USUAL_PER_HEAD = Map.of(Space.HIGH, 1_500.0, Space.LOW, 2_500.0,
            Space.NULL, 3_500.0, Space.WORMHOLE, 3_500.0, Space.POCHVEN, 3_500.0);

    public record Candidate(long characterId, String name, int consolidation, int upgrades, int customsCode,
                            int colonies, Set<Planet> planets) {

        public int mostColonies() {
            return Math.min(PlanetPlan.MOST_COLONIES, consolidation + 1);
        }

        public int freeColonies(boolean startOver) {
            return startOver ? mostColonies() : Math.max(0, mostColonies() - colonies);
        }

        public boolean canColonise() {
            return upgrades > 0;
        }

        Colonist colonist(boolean startOver) {
            return new Colonist(characterId, name, CommandCenter.level(upgrades), customsCode,
                    freeColonies(startOver), startOver ? Set.of() : planets);
        }
    }

    public record Extraction(double perHead, int extractors) {

        public boolean isMeasured() {
            return extractors > 0;
        }
    }

    public record Situation(PlanetChains chains, List<Candidate> candidates, Map<Space, Extraction> extraction) {

        public static final Situation NOTHING = new Situation(
                new PlanetChains(new PlanetCatalog(Map.of(), Map.of())), List.of(), Map.of());

        public Extraction extraction(Space space) {
            return extraction.getOrDefault(space, new Extraction(USUAL_PER_HEAD.get(space), 0));
        }

        public double perHead(Space space, PlanetPlanSetup setup) {
            return setup.perHead().getOrDefault(space, extraction(space).perHead());
        }
    }

    private final SettingsDao settingsDao;
    private final CharacterService characterService;
    private final CharacterSkillDao characterSkillDao;
    private final PlanetaryService planetaryService;
    private final PlanetCatalogService planetCatalogService;
    private final StarMapService starMapService;
    private final PlanetPlaces places;

    public PlanetPlanService(SettingsDao settingsDao, CharacterService characterService,
                             CharacterSkillDao characterSkillDao, PlanetaryService planetaryService,
                             PlanetCatalogService planetCatalogService, StarMapService starMapService) {
        this.settingsDao = settingsDao;
        this.characterService = characterService;
        this.characterSkillDao = characterSkillDao;
        this.planetaryService = planetaryService;
        this.planetCatalogService = planetCatalogService;
        this.starMapService = starMapService;
        this.places = new PlanetPlaces(starMapService::saved);
    }

    public PlanetPlaces places() {
        return places;
    }

    public PlanetPlanSetup setup() {
        String json = settingsDao.getOrDefault(SettingsDao.PLANET_PLAN, "");
        if (!json.isBlank()) {
            try {
                return MAPPER.readValue(json, PlanetPlanSetup.class);
            } catch (JsonProcessingException e) {
                LOG.log(Level.WARNING, "Couldn't read the saved planetary plan", e);
            }
        }
        return PlanetPlanSetup.USUAL;
    }

    public void save(PlanetPlanSetup setup) {
        try {
            settingsDao.set(SettingsDao.PLANET_PLAN, MAPPER.writeValueAsString(setup));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to save the planetary plan", e);
        }
    }

    public Situation situation() {
        planetCatalogService.refreshIfStale();
        starMapService.refreshIfStale();
        places.prepare();
        List<PlanetColony> colonies = planetaryService.colonies();
        return new Situation(new PlanetChains(planetCatalogService.catalog()), candidates(colonies),
                extraction(colonies));
    }

    private List<Candidate> candidates(List<PlanetColony> colonies) {
        Map<Long, Map<Integer, Integer>> levels = characterSkillDao.activeLevels();
        List<Candidate> candidates = new ArrayList<>();
        for (EveCharacter character : characterService.listCharactersMainFirst()) {
            long id = character.characterId();
            Map<Integer, Integer> skills = levels.getOrDefault(id, Map.of());
            List<PlanetColony> own = colonies.stream().filter(colony -> colony.characterId() == id).toList();
            candidates.add(new Candidate(id, character.characterName(),
                    skills.getOrDefault(INTERPLANETARY_CONSOLIDATION, 0),
                    skills.getOrDefault(COMMAND_CENTER_UPGRADES, 0),
                    skills.getOrDefault(CUSTOMS_CODE_EXPERTISE, 0), own.size(),
                    own.stream().map(PlanetPlanService::planet).filter(Objects::nonNull)
                            .collect(Collectors.toUnmodifiableSet())));
        }
        return candidates;
    }

    static Planet planet(PlanetColony colony) {
        List<Planet> planets = PlanetAtlas.planetsOf(colony.systemId());
        String name = colony.planetName() == null ? "" : colony.planetName().strip();
        OptionalInt number = RomanNumerals.parse(name.substring(name.lastIndexOf(' ') + 1));
        if (number.isPresent()) {
            return planets.stream().filter(planet -> planet.number() == number.getAsInt()).findFirst().orElse(null);
        }
        Optional<PlanetType> type = PlanetType.named(colony.planetType());
        List<Planet> ofType = planets.stream().filter(planet -> type.filter(planet.type()::equals).isPresent())
                .toList();
        return ofType.size() == 1 ? ofType.getFirst() : null;
    }

    private Map<Space, Extraction> extraction(List<PlanetColony> colonies) {
        Map<Space, List<Double>> measured = new EnumMap<>(Space.class);
        for (PlanetColony colony : colonies) {
            places.system(colony.systemId()).ifPresent(system -> colony.pins().stream()
                    .filter(pin -> pin.programmed() && pin.extractor().heads() > 0)
                    .mapToDouble(PlanetPlanService::perHead)
                    .filter(perHead -> perHead > 0)
                    .forEach(perHead -> measured.computeIfAbsent(system.space(), space -> new ArrayList<>())
                            .add(perHead)));
        }
        Map<Space, Extraction> extraction = new EnumMap<>(Space.class);
        measured.forEach((space, rates) -> extraction.put(space, new Extraction(median(rates), rates.size())));
        return extraction;
    }

    static double perHead(PlanetPin pin) {
        PlanetPin.Program program = pin.extractor();
        long cycles = PlanetSimulator.cycles(pin);
        if (cycles == 0) {
            return 0;
        }
        double units = LongStream.range(0, cycles).mapToDouble(cycle -> PlanetSimulator.extractorOutput(
                program.quantityPerCycle(), program.cycleSeconds(), cycle)).sum();
        double hours = cycles * program.cycleSeconds() / SECONDS_PER_HOUR;
        return units / hours / program.heads()
                / PlanetSimulator.shareOfOneDayProgram(hours / PlanetPlan.HOURS_PER_DAY);
    }

    private static double median(List<Double> values) {
        List<Double> sorted = values.stream().sorted().toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
    }

    public Optional<StarMap.Place> place(PlanetPlanSetup setup) {
        return setup.placeId() == null ? Optional.empty() : places.find(setup.placeKind(), setup.placeId());
    }

    public PlanetPlanSetup placed(PlanetPlanSetup setup, Situation situation) {
        return setup.placeId() != null ? setup
                : whereMostColoniesAre(situation).map(place -> setup.in(place, 0)).orElse(setup);
    }

    Optional<StarMap.Place> whereMostColoniesAre(Situation situation) {
        return situation.candidates().stream().flatMap(candidate -> candidate.planets().stream())
                .flatMap(planet -> places.around(planet.systemId()).stream())
                .collect(Collectors.groupingBy(Function.identity(), LinkedHashMap::new, Collectors.counting()))
                .entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey);
    }

    public Optional<Area> area(PlanetPlanSetup setup) {
        return place(setup).map(place -> places.area(place, setup.jumpsAround()));
    }

    public Optional<PlanetsThere> planetsThere(PlanetPlanSetup setup) {
        return area(setup).map(area -> PlanetsThere.in(area.without(setup.leftOutSystems()).systems()));
    }

    public Optional<PlanetAnalysis> analysis(Situation situation, PlanetPlanSetup setup,
                                             PlanetAnalysis.Selling selling) {
        return area(setup).map(area -> new PlanetAnalysis(this, situation, setup, area, selling));
    }

    public Map<Long, PlanetPlan> everywhere(Situation situation, PlanetPlanSetup setup,
                                            PlanetAnalysis.Selling selling) {
        Market market = selling.market(situation.chains());
        return places.constellations().parallelStream().collect(Collectors.toMap(
                constellation -> constellation.place().id(),
                constellation -> planner(situation, places.area(constellation.place(), 0), setup, market)
                        .most(setup.productId())));
    }

    public PlanetPlanner planner(Situation situation, Area area, PlanetPlanSetup setup, Market market) {
        Map<Space, Double> perHead = new EnumMap<>(Space.class);
        Arrays.stream(Space.values()).forEach(space -> perHead.put(space, situation.perHead(space, setup)));
        return new PlanetPlanner(situation.chains(), area.without(setup.leftOutSystems()),
                colonists(situation, setup),
                new Terms(perHead, setup.visitDays(), setup.ownersTax(), setup.startFrom(), setup.bought()), market);
    }

    public List<Colonist> colonists(Situation situation, PlanetPlanSetup setup) {
        List<Colonist> own = situation.candidates().stream()
                .filter(candidate -> candidate.canColonise()
                        && !setup.leftOutCharacters().contains(candidate.characterId()))
                .map(candidate -> candidate.colonist(setup.startOver()))
                .filter(colonist -> colonist.freeColonies() > 0)
                .toList();
        int extra = own.isEmpty() ? Math.max(1, setup.extraCharacters()) : setup.extraCharacters();
        return Stream.concat(own.stream(), Colonist.extra(extra).stream()).toList();
    }
}
