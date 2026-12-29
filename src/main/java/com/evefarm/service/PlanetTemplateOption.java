package com.evefarm.service;

import com.evefarm.model.Planet;
import com.evefarm.model.PlanetSystem;
import com.evefarm.service.PlanetPlan.Money;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.service.PlanetTemplateWork.Flow;

import java.util.List;
import java.util.Optional;

// a file of EVE's folder is the same on every planet; without one it is Isolated Tech's, made anew for each planet
public record PlanetTemplateOption(String name, Stored file, Planet madeFor, PlanetTemplateWork work, Flow most,
                                   List<Spot> spots) {

    // what the template does on one planet; share is how much of the time between two visits it works, and perHead
    // what each of its heads brings an hour
    public record Spot(PlanetSystem system, Planet planet, PlanetTemplateWork work, boolean fits, boolean taken,
                       int heads, double perHead, double cpu, double power, Flow flow, double share, Money money,
                       String doubt, List<String> colonies) {

        public String name() {
            return system.nameOf(planet);
        }

        public double perDay(double perHour) {
            return perHour * PlanetPlan.HOURS_PER_DAY * share;
        }

        double madePerDay() {
            return perDay(flow.takenAway().values().stream().mapToDouble(Double::doubleValue).sum());
        }
    }

    static PlanetTemplateOption of(Stored file, PlanetTemplateWork work, List<Spot> spots) {
        return new PlanetTemplateOption(file.name(), file, null, work, work.most(), spots);
    }

    static PlanetTemplateOption own(String name, Planet madeFor, PlanetTemplateWork work, List<Spot> spots) {
        return new PlanetTemplateOption(name, null, madeFor, work, work.most(), spots);
    }

    public boolean isOwn() {
        return file == null;
    }

    public PlanetTemplateWork workOn(Spot spot) {
        return spot == null ? work : spot.work();
    }

    public String nameOn(Spot spot) {
        return isOwn() ? workOn(spot).template().comment() : name;
    }

    public Stored fileFor(Spot spot) {
        return isOwn() ? PlanetTemplateMaker.file(workOn(spot), spot == null ? madeFor : spot.planet()) : file;
    }

    public Optional<Spot> best() {
        return spots.stream().findFirst().filter(Spot::fits);
    }

    public long fitting() {
        return spots.stream().filter(Spot::fits).count();
    }
}
