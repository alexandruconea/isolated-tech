package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetType;
import com.evefarm.service.ColonyDesign.Job;
import com.evefarm.service.ColonyDesign.Site;
import com.evefarm.service.PlanetPlan.Colonist;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

final class ColonyPacking {

    private static final int UNREACHABLE = 50;
    private static final int MOST_JOBS = 5;
    private static final int HALVINGS = 18;
    private static final double NOTHING = 1e-9;
    private static final double SMALLEST_SHARE = 0.1;
    private static final double JUMPS_PER_NEIGHBOR = 0.75;
    private static final double JUMPS_PER_KM = 1 / 50_000.0;
    private static final double SHARE_PER_JUMP = 0.04;
    private static final double SHARE_PER_FINISHED_NEED = 0.15;
    private static final double SHARE_PER_SCARCE_PLANET = 0.8;
    private static final double SHARE_LEFT_TO_CHANCE = 0.3;
    private static final int TRIES = 20;

    record Spot(int system, Planet planet, double perHead) {
    }

    record Need(ColonyWork work, double perUnit) {
    }

    record Placed(int colonist, int spot, List<Job> jobs) {
    }

    record Found(double perHour, List<Placed> colonies) {

        static final Found NOTHING = new Found(0, List.of());
    }

    private record Choice(int spot, double amount, Map<Integer, Double> others, double score) {
    }

    private final List<Colonist> colonists;
    private final List<Spot> spots;
    private final int[][] jumps;
    private final double hoursBetweenVisits;
    private final ColonyWork factory;
    private final List<Need> needs;
    private final double[][] mostMade;
    private final double[][][] mostExtracted;
    private final double[] mostOfNeed;
    private final int[] hosts;
    private final Set<PlanetType> types = EnumSet.noneOf(PlanetType.class);
    private final int hub;

    ColonyPacking(List<Colonist> colonists, List<Spot> spots, int[][] jumps, double hoursBetweenVisits,
                  ColonyWork factory, List<Need> needs) {
        this.colonists = colonists;
        this.spots = spots;
        this.jumps = jumps;
        this.hoursBetweenVisits = hoursBetweenVisits;
        this.factory = factory;
        this.needs = needs;
        spots.forEach(spot -> types.add(spot.planet().type()));
        mostMade = most(factory);
        mostExtracted = needs.stream().map(need -> most(need.work())).toArray(double[][][]::new);
        mostOfNeed = Arrays.stream(mostExtracted).mapToDouble(ColonyPacking::largest).toArray();
        hosts = needs.stream().mapToInt(need -> (int) spots.stream()
                .filter(spot -> hosts(spot.planet().type(), need.work())).count()).toArray();
        hub = hub();
    }

    private double[][] most(ColonyWork work) {
        double[][] most = new double[CommandCenter.values().length][spots.size()];
        if (work != null) {
            Set<CommandCenter> levels = EnumSet.noneOf(CommandCenter.class);
            colonists.forEach(colonist -> levels.add(colonist.commandCenter()));
            for (CommandCenter level : levels) {
                for (int spot = 0; spot < spots.size(); spot++) {
                    if (hosts(spots.get(spot).planet().type(), work)) {
                        most[level.ordinal()][spot] =
                                ColonyDesign.most(site(level, spot), List.of(), work, Double.MAX_VALUE);
                    }
                }
            }
        }
        return most;
    }

    private static boolean hosts(PlanetType type, ColonyWork work) {
        return type.resources().containsAll(work.extracted().keySet())
                && (type.hostsHighTech() || !work.needsHighTech());
    }

    private static double largest(double[][] amounts) {
        return Arrays.stream(amounts).flatMapToDouble(Arrays::stream).max().orElse(0);
    }

    Site site(CommandCenter level, int spot) {
        return new Site(level, spots.get(spot).planet().radiusKm(), spots.get(spot).perHead(), hoursBetweenVisits);
    }

    private int hub() {
        int hub = 0;
        double least = Double.MAX_VALUE;
        for (int system = 0; system < jumps.length; system++) {
            double away = factory == null ? 0 : Math.max(1, needs.size()) * nearest(system, spot -> factoryFits(spot));
            for (Need need : needs) {
                away += nearest(system, spot -> hosts(spots.get(spot).planet().type(), need.work()));
            }
            if (away < least) {
                least = away;
                hub = system;
            }
        }
        return hub;
    }

    private boolean factoryFits(int spot) {
        return Arrays.stream(mostMade).anyMatch(amounts -> amounts[spot] > 0);
    }

    private int nearest(int system, IntPredicate suits) {
        return IntStream.range(0, spots.size()).filter(suits).map(spot -> jumps(system, spot)).min()
                .orElse(UNREACHABLE);
    }

    private int jumps(int system, int spot) {
        int away = jumps[system][spots.get(spot).system()];
        return away < 0 ? UNREACHABLE : away;
    }

    Found most() {
        double low = 0;
        double high = moreThanPossible();
        Found most = Found.NOTHING;
        for (int i = 0; i < HALVINGS && high > 0; i++) {
            double middle = (low + high) / 2;
            Found found = forRate(middle);
            if (found == null) {
                high = middle;
            } else {
                low = middle;
                most = found;
            }
        }
        return most;
    }

    private double moreThanPossible() {
        double colonies = factory == null ? 0 : 1 / largest(mostMade);
        for (int need = 0; need < needs.size(); need++) {
            colonies += needs.get(need).perUnit() / mostOfNeed[need];
        }
        double free = colonists.stream().mapToInt(Colonist::freeColonies).sum();
        return Double.isFinite(colonies) ? 2 * free / colonies : 0;
    }

    Found forRate(double perHour) {
        for (int attempt = 0; attempt < TRIES; attempt++) {
            Found found = new Attempt(perHour, attempt).found();
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private final class Attempt {

        private final double perHour;
        private final boolean scarceFirst;
        private final double chance;
        private final Random random;
        private final double[] left;
        private final int[] free = colonists.stream().mapToInt(Colonist::freeColonies).toArray();
        private final boolean[][] used = new boolean[colonists.size()][spots.size()];
        private final int[] neighbors = new int[spots.size()];
        private final List<Placed> placed = new ArrayList<>();

        Attempt(double perHour, int number) {
            this.perHour = perHour;
            scarceFirst = number % 2 == 1;
            chance = number < 2 ? 0 : SHARE_LEFT_TO_CHANCE;
            random = new Random(number);
            left = needs.stream().mapToDouble(need -> need.perUnit() * perHour).toArray();
            for (int colonist = 0; colonist < colonists.size(); colonist++) {
                for (int spot = 0; spot < spots.size(); spot++) {
                    used[colonist][spot] = colonists.get(colonist).taken().contains(spots.get(spot).planet());
                }
            }
        }

        Found found() {
            double toMake = factory == null ? 0 : perHour;
            while (toMake > NOTHING) {
                double made = place(factory, toMake, mostMade, -1);
                if (made <= 0) {
                    return null;
                }
                toMake -= made;
            }
            for (int need = next(); need >= 0; need = next()) {
                double extracted = place(needs.get(need).work(), left[need], mostExtracted[need], need);
                if (extracted <= 0) {
                    return null;
                }
                left[need] -= extracted;
            }
            return new Found(perHour, placed);
        }

        private int next() {
            int next = -1;
            for (int need = 0; need < left.length; need++) {
                if (left[need] > NOTHING && (next < 0 || comesBefore(need, next))) {
                    next = need;
                }
            }
            return next;
        }

        private boolean comesBefore(int need, int other) {
            return scarceFirst && hosts[need] != hosts[other] ? hosts[need] < hosts[other]
                    : left[need] / mostOfNeed[need] > left[other] / mostOfNeed[other];
        }

        private double place(ColonyWork work, double wanted, double[][] most, int need) {
            for (int colonist = 0; colonist < free.length; colonist++) {
                if (free[colonist] == 0) {
                    continue;
                }
                Choice best = null;
                for (PlanetType type : types) {
                    Choice choice = choice(type, colonist, work, wanted, most, need);
                    if (choice != null && (best == null || choice.score() > best.score())) {
                        best = choice;
                    }
                }
                if (best != null) {
                    settle(colonist, work, best);
                    return best.amount();
                }
            }
            return 0;
        }

        private Choice choice(PlanetType type, int colonist, ColonyWork work, double wanted, double[][] most,
                              int need) {
            double[] amounts = most[colonists.get(colonist).commandCenter().ordinal()];
            int spot = cheapest(type, colonist, amounts);
            if (spot < 0) {
                return null;
            }
            double amount = Math.min(wanted, amounts[spot]);
            Map<Integer, Double> others = amount < wanted ? Map.of()
                    : others(colonist, spot, new Job(work, amount), need);
            double score = amount / amounts[spot] - SHARE_PER_JUMP * cost(spot) + chance * random.nextGaussian();
            for (int other = 0; other < left.length; other++) {
                Double extracted = others.get(other);
                if (extracted != null) {
                    score += value(other, extracted);
                } else if (other != need && left[other] > NOTHING && hosts(type, needs.get(other).work())) {
                    score -= SHARE_PER_SCARCE_PLANET / hosts[other];
                }
            }
            return new Choice(spot, amount, others, score);
        }

        private int cheapest(PlanetType type, int colonist, double[] amounts) {
            int cheapest = -1;
            for (int spot = 0; spot < amounts.length; spot++) {
                if (amounts[spot] > 0 && !used[colonist][spot] && spots.get(spot).planet().type() == type
                        && (cheapest < 0 || cost(spot) < cost(cheapest))) {
                    cheapest = spot;
                }
            }
            return cheapest;
        }

        private double cost(int spot) {
            return jumps(hub, spot) + JUMPS_PER_NEIGHBOR * neighbors[spot]
                    + JUMPS_PER_KM * spots.get(spot).planet().radiusKm();
        }

        private double value(int need, double amount) {
            return amount / mostOfNeed[need] + (amount >= left[need] - NOTHING ? SHARE_PER_FINISHED_NEED : 0);
        }

        private Map<Integer, Double> others(int colonist, int spot, Job main, int mainNeed) {
            CommandCenter level = colonists.get(colonist).commandCenter();
            Site site = site(level, spot);
            List<Job> jobs = new ArrayList<>(List.of(main));
            Map<Integer, Double> others = new LinkedHashMap<>();
            while (jobs.size() < MOST_JOBS) {
                int best = -1;
                double bestAmount = 0;
                for (int need = 0; need < left.length; need++) {
                    double alone = mostExtracted[need][level.ordinal()][spot];
                    if (need == mainNeed || left[need] <= NOTHING || alone <= 0 || others.containsKey(need)) {
                        continue;
                    }
                    double amount = ColonyDesign.most(site, jobs, needs.get(need).work(), left[need]);
                    double whole = needs.get(need).perUnit() * perHour;
                    if (amount >= Math.min(whole - NOTHING, alone * SMALLEST_SHARE)
                            && (best < 0 || value(need, amount) > value(best, bestAmount))) {
                        best = need;
                        bestAmount = amount;
                    }
                }
                if (best < 0) {
                    return others;
                }
                others.put(best, bestAmount);
                jobs.add(new Job(needs.get(best).work(), bestAmount));
            }
            return others;
        }

        private void settle(int colonist, ColonyWork work, Choice choice) {
            List<Job> jobs = new ArrayList<>(List.of(new Job(work, choice.amount())));
            choice.others().forEach((need, amount) -> {
                jobs.add(new Job(needs.get(need).work(), amount));
                left[need] -= amount;
            });
            placed.add(new Placed(colonist, choice.spot(), jobs));
            free[colonist]--;
            used[colonist][choice.spot()] = true;
            neighbors[choice.spot()]++;
        }
    }
}
