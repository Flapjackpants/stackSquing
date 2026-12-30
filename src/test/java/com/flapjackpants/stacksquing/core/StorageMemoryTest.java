package com.flapjackpants.stacksquing.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flapjackpants.stacksquing.core.StorageMemory.Box;
import com.flapjackpants.stacksquing.core.StorageMemory.Container;
import com.flapjackpants.stacksquing.core.StorageMemory.Spot;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageMemoryTest {
    private static StorageMemory sample() {
        StorageMemory m = new StorageMemory();
        StorageMemory.Dimension d = m.dimension("overworld");
        d.area = List.of(Box.between(new Spot(5, 70, 5), new Spot(-5, 60, 0)),
                Box.between(new Spot(0, 60, 0), new Spot(9, 70, 9)));
        d.put(new Spot(1, 65, 1), new Container(null, Map.of("stone", 10, "dirt", 1)));   // in both boxes
        d.put(new Spot(-6, 65, 1), new Container(new Spot(-5, 65, 1), Map.of("stone", 5)));   // other half inside
        d.put(new Spot(1, 71, 1), new Container(null, Map.of("stone", 100)));
        m.dimension("nether").put(new Spot(1, 65, 1), new Container(null, Map.of("stone", 1000)));
        return m;
    }

    @Test
    void sumsOnlyContainersInsideAnArea() {
        assertEquals(Map.of("stone", 15, "dirt", 1), sample().itemsInAreas());
    }

    @Test
    void emptiedContainersAreForgotten() {
        StorageMemory.Dimension d = sample().dimension("overworld");
        Spot spot = new Spot(1, 65, 1);
        assertFalse(d.put(spot, new Container(null, Map.of("stone", 10, "dirt", 1))));
        assertTrue(d.put(spot, new Container(null, Map.of())));
        assertFalse(d.containers.containsKey(spot));
        assertFalse(d.put(spot, new Container(null, Map.of())));
    }

    @Test
    void survivesSavingAndDamage(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("storage/world.json");
        StorageMemory m = sample();
        m.enderChest = Map.of("gravel", 3);
        m.save(file);
        StorageMemory loaded = StorageMemory.load(file);
        assertEquals(m.itemsInAreas(), loaded.itemsInAreas());
        assertEquals(m.enderChest, loaded.enderChest);
        assertEquals(m.dimension("nether").containers, loaded.dimension("nether").containers);
        Files.writeString(file, "{\"dimensions\":[");
        assertEquals(Map.of(), StorageMemory.load(file).itemsInAreas());
    }
}
