package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class SpawnSelectorTest {
    @Test
    void selectsEligibleGroupOnly() {
        Cuboid bounds = new Cuboid(new BlockPos(0,0,0), new BlockPos(10,10,10));
        SpawnGroup early = new SpawnGroup("early", List.of(new BlockPos(3,1,3)), 1, 1, true, 1, 2,
                Set.of("WALKER"), Set.of("NONE"), 3, 4, 4, 4);
        SpawnGroup late = new SpawnGroup("late", List.of(new BlockPos(4,1,4)), 1, 1, true, 3, 10,
                Set.of("WALKER"), Set.of("NONE"), 3, 4, 4, 4);
        MapDefinition def = new MapDefinition("t", "t", "laststand_t", bounds, new BlockPos(1,1,1), 1.8,
                new BlockPos(2,1,2), 0f, List.of(early, late), List.of(), Map.of(Material.OAK_PLANKS, 10), 10, new File("."),
                new BlockPos(0,0,0), 0f);
        assertEquals("early", SpawnSelector.groupFor(def, 1, "NONE", "WALKER").id());
        assertEquals("late", SpawnSelector.groupFor(def, 5, "NONE", "WALKER").id());
        assertNull(SpawnSelector.groupFor(def, 1, "FOG", "WALKER"));
        assertNull(SpawnSelector.groupFor(def, 1, "NONE", "BOMBER"));
    }
}
