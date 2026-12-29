package com.evefarm.ui;

import com.evefarm.model.CommandCenter;
import com.evefarm.service.PlanetTemplateOption.Spot;
import com.evefarm.ui.column.ColumnDef;
import com.evefarm.ui.column.ColumnTableModel;
import com.evefarm.ui.column.Count;
import com.evefarm.ui.column.Isk;

import java.util.List;

final class PlanetTemplateSpotsTableModel extends ColumnTableModel<PlanetTemplateSpotsTableModel.Row> {

    record Row(Spot spot, int headsWanted, CommandCenter commandCenter) {
    }

    private static final List<ColumnDef<Row>> COLUMNS = List.of(
            new ColumnDef<>("planet", "Planet", EveEntity.class,
                    row -> EveEntity.item(row.spot().name(), row.spot().planet().type().typeId()), "The planet"),
            new ColumnDef<>("fits", "Fits", String.class,
                    row -> PlanetTemplateText.fit(row.spot(), row.headsWanted(), row.commandCenter()),
                    "Whether the buildings and their links fit in the command center of the character you chose"),
            new ColumnDef<>("profit", "ISK/Day", Isk.class,
                    row -> PlanetTemplatesTableModel.Row.profit(row.spot()),
                    "What it brings a day there, after the customs taxes and the fees"),
            new ColumnDef<>("cpu", "CPU", String.class,
                    row -> PlanetTemplateText.load(row.spot().cpu(), row.commandCenter().cpu()),
                    "How much of the CPU of the command center it takes. Links are longer on large planets"),
            new ColumnDef<>("power", "Power", String.class,
                    row -> PlanetTemplateText.load(row.spot().power(), row.commandCenter().power()),
                    "How much of the power of the command center it takes. Links are longer on large planets"),
            new ColumnDef<>("radius", "Radius (km)", Count.class, row -> new Count(row.spot().planet().radiusKm()),
                    "How large the planet is"),
            new ColumnDef<>("type", "Type", String.class, false, row -> row.spot().planet().type().toString(),
                    "The kind of planet"),
            new ColumnDef<>("security", "Security", String.class, row -> row.spot().system().security(),
                    "The security of the system, or the class of the wormhole"),
            new ColumnDef<>("perDay", "Makes per Day", String.class, false,
                    row -> PlanetTemplateText.amounts(row.spot().flow().takenAway(), row.spot().perDay(1)),
                    "How many it makes a day there"),
            new ColumnDef<>("setup", "Set-up Cost", Isk.class, false,
                    row -> Isk.of(row.spot().money().setup()).withoutCents(),
                    "What the command center, its upgrades and the buildings cost"),
            new ColumnDef<>("colonies", "Your Colonies", String.class,
                    row -> String.join(", ", row.spot().colonies()),
                    "Your characters who already have a colony on this planet"));

    PlanetTemplateSpotsTableModel() {
        super(COLUMNS);
    }
}
