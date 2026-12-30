package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.TypeCacheDao;
import com.evefarm.esi.SdeFixture;
import com.evefarm.esi.dto.SdeCategoryDto;
import com.evefarm.esi.dto.SdeTypeDto;
import com.evefarm.model.TypeInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TypeNameCacheServiceTest {

    private static final TypeInfo RIFTER = new TypeInfo(587, "Rifter", "Frigate", "Ship", 27_289);
    private static final TypeInfo SLASHER = new TypeInfo(585, "Slasher", "Frigate", "Ship", 17_400);

    private final SdeFixture sde = new SdeFixture();
    private TypeCacheDao cache;
    private TypeNameCacheService names;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        cache = new TypeCacheDao(database);
        names = new TypeNameCacheService(sde.api, cache);
        sde.group(25, "Frigate", 6, true)
                .type(new SdeTypeDto(587, "Rifter", "", 25, true, 27_289), Map.of())
                .type(new SdeTypeDto(585, "Slasher", "", 25, true, 17_400), Map.of());
        when(sde.api.category(6)).thenReturn(Optional.of(new SdeCategoryDto(6, "Ship")));
    }

    @Test
    void everyItemIsAskedForOnceAndItsGroupToo() {
        names.resolveTypes(List.of(587, 585, 587));
        names.resolveTypes(List.of(587, 585));

        assertEquals(RIFTER, names.resolveType(587));
        assertEquals(Optional.of(SLASHER), cache.find(585));
        verify(sde.api, times(1)).type(587);
        verify(sde.api, times(1)).group(25);
        verify(sde.api, times(1)).category(6);
    }

    @Test
    void anItemNobodyKnowsIsShownByItsNumberAndAskedForAgain() {
        assertEquals("Type #99", names.resolveType(99).name());
        assertEquals(Optional.empty(), cache.find(99));

        sde.type(99, "New ship", 25, Map.of());

        assertEquals("New ship", names.resolveType(99).name());
    }

    @Test
    void anItemWhoseGroupCantBeReadIsNotSavedHalfway() {
        doThrow(new IllegalStateException("EVE's static data answered HTTP 503")).when(sde.api).group(25);

        assertEquals("Type #587", names.resolveType(587).name());
        assertEquals(Optional.empty(), cache.find(587));

        sde.group(25, "Frigate", 6, true);

        assertEquals(RIFTER, names.resolveType(587));
    }
}
