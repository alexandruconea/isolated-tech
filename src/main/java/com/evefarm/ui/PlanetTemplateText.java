package com.evefarm.ui;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetTemplate;
import com.evefarm.model.PlanetTemplate.Link;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetPlan;
import com.evefarm.service.PlanetTemplateLinks;
import com.evefarm.service.PlanetTemplateLinks.Use;
import com.evefarm.service.PlanetTemplateOption.Spot;
import com.evefarm.service.PlanetTemplateWork;
import com.evefarm.service.PlanetTemplateWork.Problem;
import com.evefarm.util.DateUtil;
import com.evefarm.util.RomanNumerals;
import com.evefarm.util.Text;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class PlanetTemplateText {

    private static final double SECONDS_PER_HOUR = 3_600;

    static String describe(Problem problem, PlanetChains chains) {
        int count = problem.count();
        boolean one = count == 1;
        return switch (problem.flaw()) {
            case NO_INPUT -> factories(problem, chains) + (one ? " doesn't" : " don't") + " get enough "
                    + chains.name(problem.inputId());
            case OUTPUT_LOST -> "What " + factories(problem, chains) + (one ? " makes" : " make")
                    + " isn't sent anywhere";
            case NO_RECIPE -> Text.count(count, "factory") + (one ? " has" : " have") + " nothing to make";
            case NO_RESOURCE -> Text.count(count, "extractor") + (one ? " has" : " have") + " nothing to extract";
            case TOO_FAR -> Text.count(count, "route") + (one ? " goes" : " go")
                    + " through more than 5 buildings, which EVE doesn't allow";
            case NO_LINK -> Text.count(count, "route") + (one ? " goes" : " go") + " where there is no link";
            case UNKNOWN_BUILDING -> Text.count(count, "building")
                    + (one ? " isn't" : " aren't") + " known to Isolated Tech, so the sums leave "
                    + (one ? "it" : "them") + " out";
        };
    }

    private static String factories(Problem problem, PlanetChains chains) {
        return Text.count(problem.count(), chains.name(problem.productId()) + " factory");
    }

    static String buildings(PlanetTemplateWork work) {
        List<String> parts = new ArrayList<>();
        work.counts().forEach((building, count) -> {
            if (building == PlanetBuilding.EXTRACTOR) {
                parts.add(building.counted(count) + " with "
                        + PlanetBuilding.EXTRACTOR_HEAD.counted(work.template().heads()));
            } else {
                parts.add(building.counted(count));
            }
        });
        parts.add(Text.count(work.template().links().size(), "link"));
        return String.join(", ", parts);
    }

    static String stores(PlanetTemplateWork work) {
        return Stream.of(PlanetBuilding.LAUNCHPAD, PlanetBuilding.STORAGE).filter(work.counts()::containsKey)
                .map(store -> store.counted(work.counts().get(store)).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" and "));
    }

    // which one of its kind it is, when there are more
    static String numberOf(PlanetTemplateWork work, int building) {
        PlanetBuilding kind = work.kind(building);
        return kind == null || kind.capacity() == 0 || work.counts().get(kind) == 1 ? ""
                : String.valueOf(IntStream.rangeClosed(0, building).filter(i -> work.kind(i) == kind).count());
    }

    static String nameOf(PlanetTemplateWork work, int building, PlanetChains chains) {
        PlanetBuilding kind = work.kind(building);
        return kind == null ? chains.name(work.template().buildings().get(building).typeId())
                : (kind.title() + " " + numberOf(work, building)).strip();
    }

    static String describe(Link link, PlanetTemplateLinks links, PlanetChains chains) {
        Use use = links.use(link);
        return "Link of level " + link.level() + ", " + Text.count(Math.round(use.km())) + " km long on a planet of "
                + Text.count(links.radiusKm()) + " km\nTakes " + loads(use.cpu(), use.power()) + "\n"
                + (use.items().isEmpty() ? "No route goes through it" : carries(use) + "\n"
                + PlanetText.names(chains, use.items()));
    }

    private static String carries(Use use) {
        String most = PlanetText.units(use.capacity()) + " m³ an hour";
        return use.volume() <= 0 ? "Can carry " + most
                : "Carries " + (use.isEstimate() ? "about " : "") + carried(use.volume()) + " of " + most
                + ", " + (use.share() < 0.01 ? "under 1%" : load(use.volume(), use.capacity()));
    }

    private static String carried(double volume) {
        return volume < 10 ? PlanetText.units(volume) : Text.count(Math.round(volume));
    }

    static String loads(double cpu, double power) {
        return Text.count((long) Math.ceil(cpu)) + " CPU and " + Text.count((long) Math.ceil(power)) + " power";
    }

    static String madeFor(PlanetTemplate template) {
        return "for a command center of level " + template.commandCenterLevel();
    }

    static String amounts(Map<Integer, Double> perHour, double hours) {
        return perHour.values().stream().map(units -> PlanetText.units(units * hours))
                .collect(Collectors.joining(" + "));
    }

    static String list(Map<Integer, Double> perHour, double hours, PlanetChains chains) {
        return perHour.entrySet().stream()
                .map(item -> PlanetText.units(item.getValue() * hours) + " " + chains.name(item.getKey()))
                .collect(Collectors.joining(", "));
    }

    static String perDay(Map<Integer, Double> perHour) {
        return amounts(perHour, PlanetPlan.HOURS_PER_DAY);
    }

    static String lasts(double hours) {
        return Double.isInfinite(hours) ? "" : DateUtil.span(Duration.ofSeconds(Math.round(hours * SECONDS_PER_HOUR)));
    }

    static String load(double used, double most) {
        return Math.round(used / most * 100) + "%";
    }

    static String fit(Spot spot, int headsWanted, CommandCenter commandCenter) {
        if (spot.fits()) {
            return spot.heads() == headsWanted ? "Yes" : "With " + spot.heads() + " of " + headsWanted + " heads";
        }
        boolean cpu = spot.cpu() > commandCenter.cpu();
        boolean power = spot.power() > commandCenter.power();
        return "No, too little " + (cpu && power ? "CPU and power" : cpu ? "CPU" : "power");
    }

    static String level(CommandCenter commandCenter) {
        return commandCenter.level() == 0 ? "0" : RomanNumerals.of(commandCenter.level());
    }

    private PlanetTemplateText() {
    }
}
