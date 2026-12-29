package com.evefarm.ui;

import com.evefarm.model.PlanetTier;
import com.evefarm.service.PlanetChains;
import com.evefarm.service.PlanetTemplateOption;
import com.evefarm.service.PlanetTemplateOption.Spot;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

final class PlanetTemplatesTableModel extends ColumnTableModel<PlanetTemplatesTableModel.Row> {

    record Row(PlanetTemplateOption option, PlanetChains chains, boolean hasPlace) {

        private Set<Integer> made() {
            return option.most().takenAway().keySet();
        }

        private Isk profit() {
            return option.best().map(spot -> profit(spot)).orElse(Isk.NONE);
        }

        static Isk profit(Spot spot) {
            Double profit = spot.money().profit();
            return !spot.fits() || profit == null ? Isk.NONE
                    : (spot.doubt() == null ? Isk.signed(profit) : Isk.doubted(profit, spot.doubt())).withoutCents();
        }
    }

    static final String OWN = "Isolated Tech";
    static final String SAVED = "EVE's folder";
    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>("template", "Template", EveEntity.class,
                    row -> EveEntity.item(row.option().name(), row.made().stream().findFirst().orElse(0)),
                    "What Isolated Tech makes a template for, or the name of a file in EVE's folder"),
            new ColumnDef<>("profit", "ISK/Day", Isk.class, Row::profit,
                    "On the best planet there and visited as often as the Planner says: what it sells for, less what "
                            + "is bought, the customs taxes and the fees. A gray one is more than the market takes: "
                            + "point at it to see why"),
            new ColumnDef<>("fits", "Fits On", Count.class,
                    row -> row.hasPlace() ? new Count(row.option().fitting()) : null,
                    "How many of the planets there it fits, for the character you chose"),
            new ColumnDef<>("from", "From", String.class, row -> row.option().isOwn() ? OWN : SAVED,
                    "Isolated Tech makes one for each product, to fit your character and the planet. The others are "
                            + "the files in EVE's template folder"),
            new ColumnDef<>("makes", "Makes", String.class, row -> PlanetText.names(row.chains(), row.made()),
                    "What you take away from the colony"),
            new ColumnDef<>("tier", "Tier", PlanetTier.class, row -> row.made().stream().map(row.chains()::tier)
                    .max(Comparator.naturalOrder()).orElse(null),
                    "From P1, made from what is extracted, to P4, the most advanced"),
            new ColumnDef<>("perDay", "Makes per Day", String.class,
                    row -> PlanetTemplateText.perDay(row.option().most().takenAway()),
                    "How many it makes a day when its factories never wait for anything"),
            new ColumnDef<>("lasts", "Runs For", String.class,
                    row -> PlanetTemplateText.lasts(row.option().most().hours()),
                    "How long it works without a visit, until its launchpads are empty or full"),
            new ColumnDef<>("brought", "Bring", String.class,
                    row -> PlanetText.names(row.chains(), row.option().most().brought().keySet()),
                    "What you have to bring to the colony"),
            new ColumnDef<>("extracted", "Extracts", String.class, false,
                    row -> PlanetText.names(row.chains(), row.option().work().heads().keySet()),
                    "The raw resources its extractors bring up"),
            new ColumnDef<>("best", "Best Planet", String.class, false,
                    row -> row.option().best().map(Spot::name).orElse(""),
                    "The planet there on which it brings the most"),
            new ColumnDef<>("buildings", "Buildings", String.class, false,
                    row -> PlanetTemplateText.buildings(row.option().work()), "What it builds"),
            new ColumnDef<>("level", "Command Center", Count.class, false,
                    row -> new Count(row.option().work().template().commandCenterLevel()),
                    "The level of the command center it was saved for"),
            new ColumnDef<>("comment", "Name Inside", String.class, false,
                    row -> row.option().work().template().comment(), "The name you see in EVE"));

    PlanetTemplatesTableModel() {
        super(COLUMNS);
    }
}
