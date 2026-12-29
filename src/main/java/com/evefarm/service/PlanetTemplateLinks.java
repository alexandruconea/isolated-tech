package com.evefarm.service;

import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Building;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.model.PlanetTemplate.Route;
import com.evefarm.service.PlanetTemplateOption.Spot;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

// what the links of a colony take and carry on a planet, as EVE shows it
public final class PlanetTemplateLinks {

    // volume is m³ an hour; what extractors bring is only estimated
    public record Use(double km, double cpu, double power, double volume, double capacity, boolean isEstimate,
                      Set<Integer> items) {

        public double share() {
            return volume / capacity;
        }
    }

    private final PlanetTemplateWork work;
    private final int radiusKm;
    private final double perHead;

    // without knowing what a head brings, the extractors bring what the factories take
    public PlanetTemplateLinks(PlanetTemplateWork work, int radiusKm, double perHead) {
        this.work = work;
        this.radiusKm = radiusKm;
        this.perHead = perHead;
    }

    public static PlanetTemplateLinks of(PlanetTemplateOption option, Spot spot) {
        return spot == null ? new PlanetTemplateLinks(option.work(), option.isOwn() ? option.madeFor().radiusKm()
                : PlanetTemplateMaker.USUAL_RADIUS, 0)
                : new PlanetTemplateLinks(spot.work(), spot.planet().radiusKm(), spot.perHead());
    }

    public int radiusKm() {
        return radiusKm;
    }

    public double cpu() {
        return work.linksCpu(radiusKm);
    }

    public double power() {
        return work.linksPower(radiusKm);
    }

    public Use use(Link link) {
        List<Route> routes = template().routes().stream().filter(link::isOn).toList();
        double km = work.km(link, radiusKm);
        return new Use(km, LinkLoad.cpu(km, link.level()), LinkLoad.power(km, link.level()),
                routes.stream().mapToDouble(this::volume).sum(), LinkLoad.capacity(link.level()),
                routes.stream().anyMatch(this::isExtracted),
                routes.stream().map(Route::typeId).collect(Collectors.toSet()));
    }

    private PlanetTemplate template() {
        return work.template();
    }

    private double volume(Route route) {
        return units(route) * work.volume(route.typeId());
    }

    private double units(Route route) {
        return work.isWorkingFactory(route.from()) ? route.quantity() * work.cyclesOf(route.from())
                : work.isWorkingFactory(route.to()) ? route.quantity() * work.cyclesOf(route.to())
                : isExtracted(route) ? extracted(route) : 0;
    }

    private boolean isExtracted(Route route) {
        return work.kind(route.from()) == PlanetBuilding.EXTRACTOR;
    }

    private double extracted(Route route) {
        Building extractor = template().buildings().get(route.from());
        double all = template().routes().stream().filter(other -> other.from() == route.from())
                .mapToDouble(PlanetTemplateLinks::weight).sum();
        return extractor.heads() * (perHead > 0 ? perHead : wantedPerHead(route.typeId())) * weight(route) / all;
    }

    private static double weight(Route route) {
        return Math.max(1, route.quantity());
    }

    private double wantedPerHead(int raw) {
        int heads = work.heads().getOrDefault(raw, 0);
        return heads == 0 ? 0 : work.wanted().getOrDefault(raw, 0.0) / heads;
    }
}
