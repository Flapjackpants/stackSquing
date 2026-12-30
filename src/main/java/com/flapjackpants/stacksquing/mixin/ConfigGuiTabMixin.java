package com.flapjackpants.stacksquing.mixin;

import fi.dy.masa.litematica.gui.GuiConfigs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Adds the stackSquing tab; Litematica draws a button for every constant. */
@Mixin(value = GuiConfigs.ConfigGuiTab.class, remap = false)
public enum ConfigGuiTabMixin {
    STACKSQUING_SETTINGS("stacksquing.config.tab");

    @Shadow
    ConfigGuiTabMixin(String translationKey) {
    }
}
