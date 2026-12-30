package com.flapjackpants.stacksquing.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Which items auto-take moves from a container into the player's inventory. */
public record TakePlan(List<Take> takes, boolean inventoryFull) {
    /** One slot. Stacks of the same kind merge; kind is -1 for an empty slot. */
    public record Stack(int slot, int kind, String name, int count, int max) {
    }

    public record Drop(int slot, int amount) {
    }

    /** Every drop but the last fills its slot completely. */
    public record Take(int slot, int count, List<Drop> drops) {
        public int amount() {
            return drops.stream().mapToInt(Drop::amount).sum();
        }
    }

    /**
     * Takes what is still needed, but always leaves {@code keep} items in each container slot.
     *
     * @param needed amounts by item name, without what the player already carries
     */
    public static TakePlan of(List<Stack> container, List<Stack> inventory, Map<String, Integer> needed, int keep) {
        Map<String, Integer> left = new HashMap<>(needed);
        List<Stack> room = new ArrayList<>(inventory);
        List<Take> takes = new ArrayList<>();
        boolean full = false;
        for (Stack source : container) {
            int want = Math.min(source.count() - keep, left.getOrDefault(source.name(), 0));
            if (source.kind() < 0 || want <= 0) {
                continue;
            }
            List<Drop> drops = new ArrayList<>();
            int rest = want;
            for (int pass = 0; pass < 2; pass++) {   // started stacks first, then empty slots
                for (int i = 0; i < room.size() && rest > 0; i++) {
                    Stack to = room.get(i);
                    int fits = to.kind() == (pass == 0 ? source.kind() : -1)
                            ? Math.min(rest, source.max() - to.count()) : 0;
                    if (fits > 0) {
                        drops.add(new Drop(to.slot(), fits));
                        room.set(i, new Stack(to.slot(), source.kind(), source.name(), to.count() + fits, source.max()));
                        rest -= fits;
                    }
                }
            }
            full |= rest > 0;
            if (!drops.isEmpty()) {
                takes.add(new Take(source.slot(), source.count(), drops));
                left.merge(source.name(), rest - want, Integer::sum);
            }
        }
        return new TakePlan(takes, full);
    }
}
