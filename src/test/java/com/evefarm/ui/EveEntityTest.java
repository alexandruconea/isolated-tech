package com.evefarm.ui;

import com.evefarm.model.MarketTree;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.model.MarketTreeFixture;
import com.evefarm.model.Party;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.ItemIconService.EveImage;
import com.evefarm.ui.EveEntity.Kind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.evefarm.model.MarketTreeFixture.ASTERO_SKIN_ITEM;
import static com.evefarm.model.MarketTreeFixture.SHIPS;
import static com.evefarm.model.MarketTreeFixture.SHIP_SKINS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class EveEntityTest {

    @Test
    void aJournalPartyShowsAPortraitOrALogoByWhatItIs() {
        assertEquals(EveImage.portrait(3014399L), EveEntity.party(new Party(3014399L, "Yasonar Anoh", "character"))
                .image());
        assertEquals(EveImage.logo(1000125L), EveEntity.party(new Party(1000125L, "CONCORD", "corporation"))
                .image());
        assertEquals(EveImage.allianceLogo(99003581L), EveEntity.party(new Party(99003581L, "Fraternity.",
                "alliance")).image());
        assertEquals(EveImage.logo(500001L), EveEntity.party(new Party(500001L, "Caldari State", "faction"))
                .image());
    }

    @Test
    void aBlueprintAndItsCopyHaveTheirOwnPictures() {
        assertEquals(EveImage.item(587), EveEntity.item("Rifter", 587).image());
        assertEquals(EveImage.blueprint(691, false), EveEntity.blueprint("Rifter Blueprint", 691, false).image());
        assertEquals(EveImage.blueprint(691, true), EveEntity.blueprint("Rifter Blueprint", 691, true).image());
        assertNull(EveEntity.NONE.image());
    }

    @Test
    void aSkinIsKnownByItsNameAndGetsAnIconInsteadOfAPicture() {
        ItemIconService icons = mock(ItemIconService.class);
        for (String name : List.of("Astero Blood Raiders SKIN", "Rifter Krusual SKIN (30 Days)")) {
            EveEntity skin = EveEntity.item(name, 36951);
            assertNull(skin.image(), name);
            assertEquals(32, skin.icon(icons, 32).getIconWidth(), name);
        }
        verifyNoInteractions(icons);

        for (String name : List.of("Drake & Rupture SKIN Crate", "SKIN", "Small Skill Injector (3)", "Rifter", "")) {
            EveEntity.item(name, 587).icon(icons, 20);
        }
        EveEntity.item(null, 587).icon(icons, 20);
        verify(icons, times(6)).liveImage(EveImage.item(587), 20);
    }

    @Test
    void onTheMarketASkinIsKnownByItsGroup() {
        MarketTree tree = MarketTreeFixture.treeWithSkins();
        Item crate = new Item(53055, 64, "Halloween Horrors Astero SKIN", 1);

        assertEquals(new EveEntity("Ship SKINs", Kind.SKIN, 44219L), EveEntity.sold(SHIP_SKINS, tree));
        assertEquals(new EveEntity("Astero SOE Fire Cell", Kind.SKIN, 44219L),
                EveEntity.sold(ASTERO_SKIN_ITEM, tree));
        assertEquals(new EveEntity("Ships", Kind.ITEM, 587L), EveEntity.sold(SHIPS, tree));
        assertEquals(new EveEntity(crate.name(), Kind.ITEM, 53055L), EveEntity.sold(crate, tree));
    }

    @Test
    void placesAndUnknownPartiesHaveNoPicture() {
        assertNull(EveEntity.party(new Party(60003760L, "Jita IV - Moon 4", "station")).image());
        assertNull(EveEntity.party(new Party(95465499L, "#95465499", null)).image());
        assertNull(EveEntity.party(new Party(null, null, null)).image());
        assertEquals("", EveEntity.party(new Party(null, null, null)).toString());
    }
}
