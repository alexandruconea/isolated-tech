package com.evefarm.service;

import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.PlanetPlaces.Nearest;
import com.evefarm.service.PlanetPlanService.Candidate;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.PlanetPlanner.Area;
import com.evefarm.service.PlanetPlanner.Market;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class PlanetAdvisor {

    private static final double WORTH_SAYING = 0.02;
    private static final int MOST_LEVEL = 5;

    public sealed interface Change {
    }

    public record Training(String character, int skillId, int level) implements Change {
    }

    public record OneMoreCharacter() implements Change {
    }

    public record Buying(int typeId) implements Change {
    }

    public record Advice(Change change, double share, Double iskPerDay) {
    }

    private final PlanetPlanService service;
    private final Situation situation;
    private final Area area;
    private final PlanetPlanSetup setup;
    private final Market market;

    public PlanetAdvisor(PlanetPlanService service, Situation situation, Area area, PlanetPlanSetup setup,
                         Market market) {
        this.service = service;
        this.situation = situation;
        this.area = area;
        this.setup = setup;
        this.market = market;
    }

    public List<Advice> advice(PlanetPlan plan) {
        return Stream.of(training(plan), oneMore(plan), buying(plan)).flatMap(List::stream)
                .sorted(Comparator.comparingDouble(Advice::share).reversed()).toList();
    }

    private List<Advice> training(PlanetPlan plan) {
        List<Advice> advice = new ArrayList<>();
        for (Candidate candidate : situation.candidates()) {
            if (setup.leftOutCharacters().contains(candidate.characterId())) {
                continue;
            }
            if (candidate.upgrades() < MOST_LEVEL) {
                trained(plan, candidate, PlanetPlanService.COMMAND_CENTER_UPGRADES, candidate.upgrades() + 1,
                        new Candidate(candidate.characterId(), candidate.name(), candidate.consolidation(),
                                candidate.upgrades() + 1, candidate.customsCode(), candidate.colonies(),
                                candidate.planets())).ifPresent(advice::add);
            }
            if (candidate.consolidation() < MOST_LEVEL && candidate.canColonise()) {
                trained(plan, candidate, PlanetPlanService.INTERPLANETARY_CONSOLIDATION,
                        candidate.consolidation() + 1,
                        new Candidate(candidate.characterId(), candidate.name(), candidate.consolidation() + 1,
                                candidate.upgrades(), candidate.customsCode(), candidate.colonies(),
                                candidate.planets())).ifPresent(advice::add);
            }
        }
        return advice;
    }

    private Optional<Advice> trained(PlanetPlan plan, Candidate before, int skillId, int level, Candidate after) {
        List<Candidate> candidates = situation.candidates().stream()
                .map(candidate -> candidate == before ? after : candidate).toList();
        Situation then = new Situation(situation.chains(), candidates, situation.extraction());
        return compare(plan, new Training(before.name(), skillId, level),
                service.planner(then, area, setup, market));
    }

    private List<Advice> oneMore(PlanetPlan plan) {
        PlanetPlanSetup withOneMore = setup.with(setup.leftOutCharacters(), setup.extraCharacters() + 1,
                setup.startOver());
        return compare(plan, new OneMoreCharacter(),
                service.planner(situation, area, withOneMore, market)).stream().toList();
    }

    private List<Advice> buying(PlanetPlan plan) {
        PlanetChains chains = situation.chains();
        return plan.needs().keySet().stream()
                .filter(item -> item != plan.typeId() && chains.tier(item) != PlanetTier.RAW
                        && !plan.bought().containsKey(item) && market.prices().get(item) != null)
                .flatMap(item -> compare(plan, new Buying(item),
                        service.planner(situation, area, setup.buying(item, true), market)).stream())
                .toList();
    }

    private Optional<Advice> compare(PlanetPlan plan, Change change, PlanetPlanner planner) {
        PlanetPlan then = planner.most(plan.typeId());
        Double now = plan.money().profit();
        Double later = then.money().profit();
        boolean priced = now != null && later != null && now > 0;
        if (!priced && change instanceof Buying) {
            return Optional.empty();
        }
        double share = priced ? later / now - 1 : plan.isPossible() ? then.perHour() / plan.perHour() - 1 : 0;
        return share < WORTH_SAYING ? Optional.empty()
                : Optional.of(new Advice(change, share, priced ? later - now : null));
    }

    public List<Nearest> nearest(PlanetPlan plan) {
        return plan.notHere().stream().flatMap(raw -> service.places().nearest(area, raw).stream()).toList();
    }
}
