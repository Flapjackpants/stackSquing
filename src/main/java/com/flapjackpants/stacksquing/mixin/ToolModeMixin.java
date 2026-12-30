package com.flapjackpants.stacksquing.mixin;

import fi.dy.masa.litematica.tool.ToolMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Adds the fulfillment area mode. Without a schematic, Litematica treats it like Area Selection. */
@Mixin(value = ToolMode.class, remap = false)
public enum ToolModeMixin {
    STACKSQUING_FULFILLMENT_AREA("stacksquing_fulfillment_area", "stacksquing.tool_mode.fulfillment_area", false, false);

    @Shadow
    ToolModeMixin(String configName, String translationKey, boolean creativeOnly, boolean usesSchematic) {
    }
}
