package com.flapjackpants.stacksquing.client.storage;

import com.flapjackpants.stacksquing.core.StorageMemory.Box;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.selection.AreaSelection;
import fi.dy.masa.litematica.tool.ToolMode;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.Level;

/** The Litematica selection made in the fulfillment area mode. */
public final class FulfillmentArea {
    /** Added by ToolModeMixin. */
    public static final ToolMode MODE = ToolMode.valueOf("STACKSQUING_FULFILLMENT_AREA");
    /** Scrolling past the mode must not replace the area with whatever is selected. */
    private static final int SETTLE_TICKS = 40;

    private static int activeTicks;
    private static Level lastLevel;

    private FulfillmentArea() {
    }

    /** Called every tick. The selected boxes, or null while the mode is off and the last area stays in force. */
    static List<Box> selected(Level level) {
        if (level != lastLevel || DataManager.getToolMode() != MODE) {
            lastLevel = level;
            activeTicks = 0;
            return null;
        }
        AreaSelection selection = DataManager.getSelectionManager().getCurrentSelection();
        if (++activeTicks < SETTLE_TICKS || selection == null) {
            return null;
        }
        return selection.getAllSubRegionBoxes().stream()
                .filter(b -> b.getPos1() != null && b.getPos2() != null)
                .map(b -> Box.between(StorageTracker.spot(b.getPos1()), StorageTracker.spot(b.getPos2())))
                .toList();
    }
}
