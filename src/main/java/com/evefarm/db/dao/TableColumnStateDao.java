package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.SavedTexts;
import com.evefarm.util.Json;
import com.fasterxml.jackson.core.type.TypeReference;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class TableColumnStateDao {

    private static final TypeReference<List<String>> COLUMNS = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, Integer>> WIDTHS = new TypeReference<>() {
    };

    private final SavedTexts columns;
    private final SavedTexts widths;

    public TableColumnStateDao(Database database) {
        this.columns = database.savedTexts("table_column_state", "panel_key", "columns_json");
        this.widths = database.savedTexts("table_column_width", "table_key", "widths_json");
    }

    public Optional<List<String>> find(String panelKey) {
        return columns.find(panelKey).flatMap(json -> read(json, COLUMNS));
    }

    public void save(String panelKey, List<String> columnKeysInOrder) {
        columns.save(panelKey, Json.write(columnKeysInOrder));
    }

    public Map<String, Integer> findWidths(String tableKey) {
        return widths.find(tableKey).flatMap(json -> read(json, WIDTHS)).orElse(Map.of());
    }

    public void saveWidths(String tableKey, Map<String, Integer> widthsByColumnKey) {
        widths.save(tableKey, Json.write(widthsByColumnKey));
    }

    public void clearWidths(String tableKey) {
        widths.remove(tableKey);
    }

    private static <T> Optional<T> read(String json, TypeReference<T> type) {
        try {
            return Optional.ofNullable(Json.read(json, type, "the saved columns of a table"));
        } catch (IllegalStateException e) {
            return Optional.empty();
        }
    }
}
