package com.evefarm.service;

import com.evefarm.db.dao.TableColumnStateDao;

public record TableServices(TableColumnStateDao columns, SavedFilterService filters, ItemIconService icons) {
}
