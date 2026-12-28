package com.evefarm.pictures.account;

import com.evefarm.pictures.MarketPrices;
import com.evefarm.pictures.PublicFiles;
import com.evefarm.util.CsvTable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Items {

    private static final String TYPES =
            "type_cache (type_id, name, group_id, group_name, category_id, category_name, volume, cached_at)";
    private static final String PRICES = """
            price_cache (type_id, average_price, adjusted_price, updated_at, sell_max, sell_avg, sell_median,
            sell_percentile, sell_min, buy_max, buy_avg, buy_median, buy_percentile, buy_min, sell_volume,
            buy_volume)""";

    private record Group(String name, Integer category) {
    }

    static void write(Book book, PublicFiles files) {
        CsvTable types = files.csv("invTypes.csv");
        CsvTable groups = files.csv("invGroups.csv");
        CsvTable categories = files.csv("invCategories.csv");
        Map<Integer, Group> groupsById = new HashMap<>();
        groups.rows().forEach(group -> groupsById.put(groups.integer(group, "groupID"),
                new Group(groups.text(group, "groupName"), groups.integer(group, "categoryID"))));
        Map<Integer, String> categoriesById = new HashMap<>();
        categories.rows().forEach(category -> categoriesById.put(categories.integer(category, "categoryID"),
                categories.text(category, "categoryName")));
        for (List<String> type : types.rows()) {
            Integer id = types.integer(type, "typeID");
            Integer groupId = types.integer(type, "groupID");
            String name = types.text(type, "typeName");
            Group group = groupsById.get(groupId);
            if (name == null || group == null || !Integer.valueOf(1).equals(types.integer(type, "published"))) {
                continue;
            }
            book.know(name, id);
            book.add(TYPES, id, name, groupId, group.name(), group.category(), categoriesById.get(group.category()),
                    types.decimal(type, "volume"), book.now());
        }
        MarketPrices prices = book.prices();
        for (int id : prices.known()) {
            double sell = prices.of(id);
            double buy = prices.toBuyers(id);
            long onSale = prices.onSale(id);
            if (sell > 0) {
                book.add(PRICES, id, sell, sell * 0.97, book.now(), sell * 3, sell * 1.2, sell * 1.08, sell * 1.01,
                        sell, buy, buy * 0.9, buy * 0.95, buy * 0.99, sell * 0.1, onSale, onSale);
            }
        }
    }

    private Items() {
    }
}
