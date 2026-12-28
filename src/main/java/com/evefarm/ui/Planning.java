package com.evefarm.ui;

import com.evefarm.model.PlanetPlanSetup;

import java.util.function.UnaryOperator;

interface Planning {

    PlanetPlanSetup setup();

    void change(UnaryOperator<PlanetPlanSetup> how);
}
