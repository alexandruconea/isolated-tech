package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class TabVisibility {

    static Set<String> readHidden(SettingsDao settingsDao) {
        return new LinkedHashSet<>(settingsDao.getList(SettingsDao.HIDDEN_TABS, String[].class).orElse(List.of()));
    }

    static void writeHidden(SettingsDao settingsDao, Set<String> hiddenKeys) {
        settingsDao.setJson(SettingsDao.HIDDEN_TABS, hiddenKeys);
    }

    static List<String> readOrder(SettingsDao settingsDao) {
        return new ArrayList<>(settingsDao.getList(SettingsDao.TAB_ORDER, String[].class).orElse(List.of()));
    }

    static void writeOrder(SettingsDao settingsDao, List<String> orderedKeys) {
        settingsDao.setJson(SettingsDao.TAB_ORDER, orderedKeys);
    }

    static List<String> orderGroups(List<String> savedOrder, Map<String, List<String>> pageKeysByGroup) {
        boolean savedBeforeSubTabs = savedOrder.stream().anyMatch(key -> !pageKeysByGroup.containsKey(key)
                && pageKeysByGroup.values().stream().anyMatch(pageKeys -> pageKeys.contains(key)));
        List<String> order = new ArrayList<>();
        if (!savedBeforeSubTabs) {
            savedOrder.stream().filter(pageKeysByGroup::containsKey).distinct().forEach(order::add);
        }
        String previous = null;
        for (String group : pageKeysByGroup.keySet()) {
            if (!order.contains(group)) {
                order.add(previous == null ? 0 : order.indexOf(previous) + 1, group);
            }
            previous = group;
        }
        return order;
    }

    private TabVisibility() {
    }
}
