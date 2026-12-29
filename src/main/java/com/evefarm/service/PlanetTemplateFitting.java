package com.evefarm.service;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ColonyDesign.Site;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlan.Money;
import com.evefarm.service.PlanetPlanService.Candidate;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.PlanetPlanner.Market;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.service.PlanetTemplateOption.Spot;
import com.evefarm.service.PlanetTemplateWork.Flow;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Predicate;

// what templates do on the planets of a place, for one character
public final class PlanetTemplateFitting {

    private static final Comparator<Spot> MOST_FIRST = Comparator.comparing((Spot spot) -> !spot.fits())
            .thenComparing(Spot::taken)
            .thenComparing(spot -> spot.money().profit(), Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(Spot::madePerDay, Comparator.reverseOrder())
            .thenComparing(spot -> spot.planet().radiusKm())
            .thenComparing(Spot::name);
    private static final Comparator<Spot> BEST_FIRST = Comparator.comparing((Spot spot) -> !spot.fits())
            .thenComparing(Spot::taken)
            .thenComparing(Spot::heads, Comparator.reverseOrder())
            .thenComparing(spot -> spot.money().profit(), Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(spot -> spot.planet().radiusKm())
            .thenComparing(Spot::name);

    private final List<PlanetSystem> systems;
    private final Situation situation;
    private final PlanetPlanSetup setup;
    private final Selling selling;
    private final Market market;
    private final Colonist builder;
    private final CustomsTax customs;
    private final Map<Space, Double> perHead = new EnumMap<>(Space.class);
    private final PlanetTemplateMaker maker;

    PlanetTemplateFitting(List<PlanetSystem> systems, Situation situation, PlanetPlanSetup setup, Selling selling,
                          Colonist builder) {
        this.systems = systems.stream().filter(system -> !system.closed()).toList();
        this.situation = situation;
        this.setup = setup;
        this.selling = selling;
        this.market = selling.market(situation.chains());
        this.builder = builder;
        this.customs = new CustomsTax(situation.chains(), setup.ownersTax());
        this.maker = new PlanetTemplateMaker(situation.chains());
        double share = PlanetSimulator.shareOfOneDayProgram(setup.visitDays());
        for (Space space : Space.values()) {
            perHead.put(space, situation.perHead(space, setup) * share);
        }
    }

    PlanetTemplateOption option(Stored file) {
        PlanetTemplateWork work = new PlanetTemplateWork(file.template(), situation.chains());
        return PlanetTemplateOption.of(file, work, spots(work::suits, (system, planet) -> work, BEST_FIRST));
    }

    PlanetTemplateOption own(PlanetItem product) {
        int typeId = product.typeId();
        List<Spot> spots = spots(type -> maker.isMadeOn(typeId, type),
                (system, planet) -> make(typeId, planet, system.space()), MOST_FIRST);
        Planet planet = spots.isEmpty() ? maker.usualPlanet(typeId) : spots.getFirst().planet();
        return PlanetTemplateOption.own(product.name(), planet,
                spots.isEmpty() ? make(typeId, planet, Space.HIGH) : spots.getFirst().work(), spots);
    }

    private PlanetTemplateWork make(int typeId, Planet planet, Space space) {
        return maker.make(typeId, planet.type(), new Site(builder.commandCenter(), planet.radiusKm(),
                perHead.get(space), setup.visitDays() * PlanetPlan.HOURS_PER_DAY));
    }

    private List<Spot> spots(Predicate<PlanetType> suits,
                             BiFunction<PlanetSystem, Planet, PlanetTemplateWork> work, Comparator<Spot> order) {
        List<Spot> spots = new ArrayList<>();
        for (PlanetSystem system : systems) {
            for (Planet planet : system.planets()) {
                if (suits.test(planet.type())) {
                    spots.add(spot(work.apply(system, planet), system, planet));
                }
            }
        }
        spots.sort(order);
        return spots;
    }

    private Spot spot(PlanetTemplateWork work, PlanetSystem system, Planet planet) {
        int room = work.headsThatFit(builder.commandCenter(), planet.radiusKm());
        return spot(work, system, planet, room < 0 ? work.template().heads() : room, room >= 0);
    }

    // with every head it has, whether they fit or not
    public Spot asItIs(PlanetTemplateWork work, PlanetSystem system, Planet planet) {
        int heads = work.template().heads();
        return spot(work, system, planet, heads,
                work.headsThatFit(builder.commandCenter(), planet.radiusKm()) == heads);
    }

    private Spot spot(PlanetTemplateWork work, PlanetSystem system, Planet planet, int heads, boolean fits) {
        double brings = perHead.get(system.space());
        Flow flow = work.flow(brings, heads, planet.type().resources());
        double share = flow.share(setup.visitDays() * PlanetPlan.HOURS_PER_DAY);
        double day = PlanetPlan.HOURS_PER_DAY * share;
        Double sales = worth(flow.takenAway(), day * (1 - market.fees()));
        Money money = new Money(sales, worth(flow.brought(), day),
                customs.on(builder, system, flow.takenAway(), flow.brought()) * day,
                work.cost(builder.commandCenter()));
        String doubt = flow.takenAway().entrySet().stream()
                .map(item -> selling.doubt(item.getKey(), item.getValue() * day)).filter(Objects::nonNull)
                .findFirst().orElse(null);
        return new Spot(system, planet, work, fits, builder.taken().contains(planet), heads,
                brings * heads / Math.max(1, work.template().heads()),
                work.cpu(planet.radiusKm(), heads), work.power(planet.radiusKm(), heads), flow, share, money,
                doubt, situation.candidates().stream()
                .filter(candidate -> candidate.planets().contains(planet)).map(Candidate::name).toList());
    }

    private Double worth(Map<Integer, Double> perHour, double hours) {
        double worth = 0;
        for (Map.Entry<Integer, Double> item : perHour.entrySet()) {
            Double price = market.prices().get(item.getKey());
            if (price == null) {
                return null;
            }
            worth += item.getValue() * hours * price;
        }
        return worth;
    }

    List<PlanetItem> products() {
        return maker.products();
    }

    public List<PlanetSystem> systems() {
        return systems;
    }
}
