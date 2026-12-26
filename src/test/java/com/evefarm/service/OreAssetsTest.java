package com.evefarm.service;

import com.evefarm.model.AssetRow;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import com.evefarm.service.OreAssets.Place;
import com.evefarm.service.OrePile.Form;
import com.evefarm.service.OrePile.Stack;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.evefarm.model.OreFixture.CLEAR_ICICLE;
import static com.evefarm.model.OreFixture.VELDSPAR;
import static org.junit.jupiter.api.Assertions.assertEquals;

class OreAssetsTest {

    private static final OreCatalog CATALOG = OreFixture.catalog(VELDSPAR, CLEAR_ICICLE);

    private static AssetRow asset(int typeId, long quantity, String place) {
        return new AssetRow(1, 1, "Rand", typeId, "", "", "", quantity, new AssetRow.Place(1L, place, null), null,
                "Hangar", false, 1, 0, 0, false);
    }

    private static final List<Place> PLACES = OreAssets.of(List.of(asset(VELDSPAR.typeId(), 100, "Jita"),
            asset(587, 1, "Jita"), asset(CLEAR_ICICLE.typeId(), 3, "Amarr"), asset(VELDSPAR.typeId(), 50, "Jita"),
            asset(62516, 900, "Jita"), asset(VELDSPAR.typeId(), 10, "Amarr"), asset(VELDSPAR.typeId(), 0, "Dodixie")),
            CATALOG);

    @Test
    void onlyOreIceAndGasAreListedByPlace() {
        assertEquals(List.of(
                new Place("Amarr", List.of(new Stack(CLEAR_ICICLE, Form.RAW, 3), new Stack(VELDSPAR, Form.RAW, 10))),
                new Place("Jita", List.of(new Stack(VELDSPAR, Form.RAW, 150),
                        new Stack(VELDSPAR, Form.COMPRESSED, 900)))), PLACES, "the fullest place first");
        assertEquals(3_001, PLACES.getFirst().volume(), 1e-9);
    }

    @Test
    void everythingTogetherAddsUpThePlaces() {
        assertEquals(new Place("Everything you have", List.of(new Stack(CLEAR_ICICLE, Form.RAW, 3),
                new Stack(VELDSPAR, Form.RAW, 160), new Stack(VELDSPAR, Form.COMPRESSED, 900))),
                OreAssets.everything(PLACES));
    }
}
