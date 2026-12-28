package com.evefarm.ui;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketTree.Entry;
import com.evefarm.model.MarketTree.Item;

interface MarketActions {

    void show(Entry entry);

    void showQuickbar();

    void showIn(MarketPlace place);

    void toggleInQuickbar(Item item);

    void say(String status);
}
