package com.evefarm.pictures.account;

import com.evefarm.util.TypedNumber;

import java.util.Arrays;
import java.util.List;

record Row(List<String> cells) {

    static List<Row> of(String table) {
        return table.lines().filter(line -> !line.isBlank())
                .map(line -> new Row(Arrays.stream(line.split("\\|", -1)).map(String::strip).toList())).toList();
    }

    String text(int cell) {
        return cells.get(cell);
    }

    String textOrNull(int cell) {
        return cells.get(cell).isEmpty() ? null : cells.get(cell);
    }

    double number(int cell) {
        return TypedNumber.amount(cells.get(cell));
    }

    int whole(int cell) {
        return (int) number(cell);
    }

    Pilot pilot(int cell) {
        return Pilot.valueOf(cells.get(cell));
    }

    Place place(int cell) {
        return Place.valueOf(cells.get(cell));
    }
}
