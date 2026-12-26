package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.PlanetBuilding;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.evefarm.model.PlanetBuilding.EXTRACTOR;
import static com.evefarm.model.PlanetBuilding.EXTRACTOR_HEAD;
import static com.evefarm.model.PlanetBuilding.LAUNCHPAD;
import static com.evefarm.model.PlanetBuilding.STORAGE;

public final class ColonyDesign {

    private static final PlanetBuilding[] BUILDINGS = PlanetBuilding.values();
    private static final int HEADS_PER_EXTRACTOR = 10;
    private static final int MOST_LAUNCHPADS = 3;
    private static final double SHORTEST_LINK = 0.012008578;
    private static final double LINKS_ARE_LONGER = 1.3;
    private static final double LINK_CPU = 15;
    private static final double LINK_CPU_PER_KM = 0.2;
    private static final double LINK_POWER = 10;
    private static final double LINK_POWER_PER_KM = 0.15;
    private static final double ROUNDING = 1e-6;
    private static final int HALVINGS = 26;

    public record Site(CommandCenter commandCenter, int radiusKm, double perHead, double hoursBetweenVisits) {
    }

    public record Job(ColonyWork work, double perHour) {
    }

    private final Site site;
    private final List<Job> jobs;
    private final int[] counts = new int[BUILDINGS.length];

    ColonyDesign(Site site, List<Job> jobs) {
        this.site = site;
        this.jobs = List.copyOf(jobs);
        double brought = 0;
        double made = 0;
        for (Job job : jobs) {
            for (ColonyWork.Step step : job.work().steps()) {
                counts[step.tier().madeIn().ordinal()] += factories(job, step);
            }
            for (double raw : job.work().extracted().values()) {
                int heads = heads(job, raw);
                counts[EXTRACTOR_HEAD.ordinal()] += heads;
                counts[EXTRACTOR.ordinal()] += extractors(heads);
            }
            brought += job.perHour() * job.work().volumeBrought();
            made += job.perHour() * job.work().volumeMade();
        }
        store(Math.max(brought, made) * site.hoursBetweenVisits());
    }

    private void store(double volume) {
        counts[LAUNCHPAD.ordinal()] = 1;
        counts[STORAGE.ordinal()] = storages(volume, 1);
        while (count(LAUNCHPAD) < MOST_LAUNCHPADS && storages(volume, count(LAUNCHPAD) + 1) < count(STORAGE)
                && cpu() - STORAGE.cpu() + LAUNCHPAD.cpu() <= site.commandCenter().cpu()) {
            counts[LAUNCHPAD.ordinal()]++;
            counts[STORAGE.ordinal()]--;
        }
    }

    private static int storages(double volume, int launchpads) {
        return roundedUp(Math.max(0, volume - launchpads * LAUNCHPAD.capacity()) / STORAGE.capacity());
    }

    private static int roundedUp(double buildings) {
        return (int) Math.ceil(buildings - ROUNDING);
    }

    private static int factories(Job job, ColonyWork.Step step) {
        return roundedUp(job.perHour() * step.factories());
    }

    private int heads(Job job, double raw) {
        return roundedUp(job.perHour() * raw / site.perHead());
    }

    private static int extractors(int heads) {
        return roundedUp(heads / (double) HEADS_PER_EXTRACTOR);
    }

    static double most(Site site, List<Job> others, ColonyWork work, double wanted) {
        double high = Math.min(wanted, limit(site, work));
        if (with(site, others, work, high).fits()) {
            return high;
        }
        double low = 0;
        for (int i = 0; i < HALVINGS; i++) {
            double middle = (low + high) / 2;
            if (with(site, others, work, middle).fits()) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return low;
    }

    private static double limit(Site site, ColonyWork work) {
        double power = work.extracted().values().stream()
                .mapToDouble(raw -> raw / site.perHead() * EXTRACTOR_HEAD.power()).sum()
                + work.steps().stream()
                .mapToDouble(step -> step.factories() * step.tier().madeIn().power()).sum();
        return site.commandCenter().power() / power;
    }

    private static ColonyDesign with(Site site, List<Job> others, ColonyWork work, double perHour) {
        List<Job> jobs = new ArrayList<>(others);
        jobs.add(new Job(work, perHour));
        return new ColonyDesign(site, jobs);
    }

    boolean fits() {
        return cpu() <= site.commandCenter().cpu() && power() <= site.commandCenter().power();
    }

    public Site site() {
        return site;
    }

    public List<Job> jobs() {
        return jobs;
    }

    public int count(PlanetBuilding building) {
        return counts[building.ordinal()];
    }

    public int links() {
        int linked = 0;
        for (PlanetBuilding building : BUILDINGS) {
            linked += building == EXTRACTOR_HEAD ? 0 : count(building);
        }
        return linked - 1;
    }

    private double linkKm() {
        return site.radiusKm() * SHORTEST_LINK * LINKS_ARE_LONGER;
    }

    public double cpu() {
        double cpu = links() * (LINK_CPU + LINK_CPU_PER_KM * linkKm());
        for (PlanetBuilding building : BUILDINGS) {
            cpu += count(building) * building.cpu();
        }
        return cpu;
    }

    public double power() {
        double power = links() * (LINK_POWER + LINK_POWER_PER_KM * linkKm());
        for (PlanetBuilding building : BUILDINGS) {
            power += count(building) * building.power();
        }
        return power;
    }

    public double cost() {
        double cost = site.commandCenter().cost();
        for (PlanetBuilding building : BUILDINGS) {
            cost += count(building) * building.cost();
        }
        return cost;
    }

    public Map<Integer, Integer> factories() {
        Map<Integer, Integer> factories = new LinkedHashMap<>();
        jobs.forEach(job -> job.work().steps().forEach(step ->
                factories.merge(step.typeId(), factories(job, step), Integer::sum)));
        return factories;
    }

    public Map<Integer, Integer> heads() {
        Map<Integer, Integer> heads = new LinkedHashMap<>();
        jobs.forEach(job -> job.work().extracted().forEach((raw, units) ->
                heads.merge(raw, heads(job, units), Integer::sum)));
        return heads;
    }

    public Map<Integer, Double> made() {
        Map<Integer, Double> made = new LinkedHashMap<>();
        jobs.forEach(job -> made.merge(job.work().typeId(), job.perHour(), Double::sum));
        return made;
    }

    private Map<Integer, Double> used() {
        Map<Integer, Double> used = new LinkedHashMap<>();
        jobs.forEach(job -> job.work().brought().forEach((item, units) ->
                used.merge(item, job.perHour() * units, Double::sum)));
        return used;
    }

    public Map<Integer, Double> brought() {
        return less(used(), made());
    }

    public Map<Integer, Double> takenAway() {
        return less(made(), used());
    }

    private static Map<Integer, Double> less(Map<Integer, Double> amounts, Map<Integer, Double> takenOff) {
        Map<Integer, Double> left = new LinkedHashMap<>();
        amounts.forEach((item, amount) -> {
            double rest = amount - takenOff.getOrDefault(item, 0.0);
            if (rest > ROUNDING) {
                left.put(item, rest);
            }
        });
        return left;
    }
}
