package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetSystem;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlanService.Candidate;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.PlanetPlanner.Area;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.service.PlanetTemplateOption.Spot;
import com.evefarm.util.RomanNumerals;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

public final class PlanetTemplateService {

    private final PlanetTemplateFolder folder;
    private final PlanetPlanService planetPlanService;

    public PlanetTemplateService(PlanetTemplateFolder folder, PlanetPlanService planetPlanService) {
        this.folder = folder;
        this.planetPlanService = planetPlanService;
    }

    public PlanetTemplateFolder folder() {
        return folder;
    }

    public static List<Colonist> builders(Situation situation) {
        List<Colonist> builders = new ArrayList<>(situation.candidates().stream().filter(Candidate::canColonise)
                .map(candidate -> candidate.colonist(false)).toList());
        builders.add(new Colonist(null, "New character", CommandCenter.LEVEL_5, 0, PlanetPlan.MOST_COLONIES,
                Set.of()));
        return builders;
    }

    // the files, then what Isolated Tech makes itself: one for each product
    public static List<PlanetTemplateOption> options(List<Stored> templates, PlanetTemplateFitting fitting) {
        return Stream.concat(templates.parallelStream().map(fitting::option),
                fitting.products().parallelStream().map(fitting::own)).toList();
    }

    public PlanetTemplateFitting fitting(Situation situation, PlanetPlanSetup setup, Selling selling,
                                         Colonist builder) {
        List<PlanetSystem> systems = planetPlanService.area(setup)
                .map(area -> area.without(setup.leftOutSystems())).map(Area::systems).orElse(List.of());
        return new PlanetTemplateFitting(systems, situation, setup, selling, builder);
    }

    public static Stored fitted(Stored original, Spot spot, Colonist builder) {
        int level = builder.commandCenter().level();
        String heads = spot.heads() == original.template().heads() ? "" : ", " + spot.heads() + " heads";
        return PlanetTemplateFolder.changed(original,
                original.name() + " - Level " + RomanNumerals.of(level) + heads, level, spot.heads());
    }

    public static boolean isReadyFor(Stored template, Spot spot, Colonist builder) {
        CommandCenter own = CommandCenter.level(template.template().commandCenterLevel());
        return own.compareTo(builder.commandCenter()) <= 0 && spot.heads() == template.template().heads()
                && spot.cpu() <= own.cpu() && spot.power() <= own.power();
    }
}
