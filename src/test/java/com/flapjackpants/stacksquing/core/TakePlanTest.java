package com.flapjackpants.stacksquing.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flapjackpants.stacksquing.core.TakePlan.Drop;
import com.flapjackpants.stacksquing.core.TakePlan.Stack;
import com.flapjackpants.stacksquing.core.TakePlan.Take;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TakePlanTest {
    private static final int STONE = 0;
    private static final int DIRT = 1;

    private static Stack stone(int slot, int count) {
        return new Stack(slot, STONE, "Stone", count, 64);
    }

    private static Stack dirt(int slot, int count) {
        return new Stack(slot, DIRT, "Dirt", count, 64);
    }

    private static List<Stack> stacks(int from, int slots, int count) {
        List<Stack> result = new ArrayList<>();
        for (int i = from; i < from + slots; i++) {
            result.add(count == 0 ? new Stack(i, -1, "", 0, 64) : stone(i, count));
        }
        return result;
    }

    private static int taken(TakePlan plan) {
        return plan.takes().stream().mapToInt(Take::amount).sum();
    }

    @Test
    void leavesTheKeptItemsInEverySlot() {
        TakePlan plan = TakePlan.of(stacks(0, 5, 64), stacks(100, 36, 0), Map.of("Stone", 1000), 1);
        assertEquals(List.of(63, 63, 63, 63, 63), plan.takes().stream().map(Take::amount).toList());
        assertFalse(plan.inventoryFull());
    }

    @Test
    void stopsAtTheNeededAmountAndIgnoresOtherItems() {
        List<Stack> chest = List.of(dirt(0, 64), stone(1, 64), stone(2, 64));
        TakePlan plan = TakePlan.of(chest, stacks(100, 36, 0), Map.of("Stone", 70), 1);
        assertEquals(List.of(new Take(1, 64, List.of(new Drop(100, 63))),
                new Take(2, 64, List.of(new Drop(100, 1), new Drop(101, 6)))), plan.takes());
    }

    @Test
    void keepZeroTakesWholeStacksAndSmallStacksStay() {
        assertEquals(128, taken(TakePlan.of(stacks(0, 2, 64), stacks(100, 36, 0), Map.of("Stone", 1000), 0)));
        assertEquals(List.of(), TakePlan.of(stacks(0, 2, 10), stacks(100, 36, 0), Map.of("Stone", 1000), 10).takes());
    }

    @Test
    void fillsWhatFitsAndReportsAFullInventory() {
        List<Stack> inventory = List.of(dirt(100, 64), stone(101, 60), dirt(102, 5));
        TakePlan plan = TakePlan.of(stacks(0, 2, 64), inventory, Map.of("Stone", 1000), 1);
        assertEquals(List.of(new Take(0, 64, List.of(new Drop(101, 4)))), plan.takes());
        assertTrue(plan.inventoryFull());
    }
}
