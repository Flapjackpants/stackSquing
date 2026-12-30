package com.flapjackpants.stacksquing.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What each container of one world or server held when it was last seen. Items are counted by registry id. */
public final class StorageMemory {
    // Positions are map keys, which Gson only writes as objects with this option.
    private static final Gson GSON = new GsonBuilder().enableComplexMapKeySerialization().create();

    public record Spot(int x, int y, int z) {
    }

    public record Box(Spot min, Spot max) {
        /** Box between two opposite corners given in any order. */
        public static Box between(Spot a, Spot b) {
            return new Box(new Spot(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z)),
                    new Spot(Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z)));
        }

        public boolean contains(Spot s) {
            return s.x >= min.x && s.x <= max.x && s.y >= min.y && s.y <= max.y && s.z >= min.z && s.z <= max.z;
        }
    }

    /** otherHalf is null unless this is a double chest, which is stored once under one of its two positions. */
    public record Container(Spot otherHalf, Map<String, Integer> items) {
    }

    public static final class Dimension {
        public final Map<Spot, Container> containers = new HashMap<>();
        /** The fulfillment area. */
        public List<Box> area = List.of();

        public boolean inArea(Spot spot, Spot otherHalf) {
            return area.stream().anyMatch(b -> b.contains(spot) || otherHalf != null && b.contains(otherHalf));
        }

        public long containersInArea() {
            return containers.entrySet().stream().filter(e -> inArea(e.getKey(), e.getValue().otherHalf())).count();
        }

        /** Remembers the contents, or forgets the container once it is empty. True if that changed anything. */
        public boolean put(Spot spot, Container container) {
            return container.items().isEmpty()
                    ? containers.remove(spot) != null
                    : !container.equals(containers.put(spot, container));
        }
    }

    private final Map<String, Dimension> dimensions = new HashMap<>();
    public Map<String, Integer> enderChest = Map.of();

    public Dimension dimension(String id) {
        return dimensions.computeIfAbsent(id, k -> new Dimension());
    }

    /** Everything inside the fulfillment areas of all dimensions. */
    public Map<String, Integer> itemsInAreas() {
        Map<String, Integer> sum = new HashMap<>();
        for (Dimension d : dimensions.values()) {
            d.containers.forEach((spot, c) -> {
                if (d.inArea(spot, c.otherHalf())) {
                    c.items().forEach((id, n) -> sum.merge(id, n, Integer::sum));
                }
            });
        }
        return sum;
    }

    /** Empty when the file is missing or damaged; contents come back as containers are seen again. */
    public static StorageMemory load(Path file) {
        try {
            StorageMemory m = GSON.fromJson(Files.readString(file), StorageMemory.class);
            return m == null ? new StorageMemory() : m;
        } catch (IOException | JsonParseException e) {
            return new StorageMemory();
        }
    }

    public void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, GSON.toJson(this));
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
