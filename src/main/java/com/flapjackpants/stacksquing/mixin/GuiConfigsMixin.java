package com.flapjackpants.stacksquing.mixin;

import com.flapjackpants.stacksquing.client.SettingsTab;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.gui.GuiConfigs;
import fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GuiConfigs.class, remap = false)
public abstract class GuiConfigsMixin {
    @Inject(method = "getConfigs", at = @At("HEAD"), cancellable = true)
    private void stacksquing$ownTab(CallbackInfoReturnable<List<ConfigOptionWrapper>> cir) {
        if (DataManager.getConfigGuiTab() == SettingsTab.TAB) {
            cir.setReturnValue(ConfigOptionWrapper.createFor(SettingsTab.OPTIONS));
        }
    }

    @Inject(method = "getAllConfigs", at = @At("RETURN"))
    private void stacksquing$allTab(CallbackInfoReturnable<List<ConfigOptionWrapper>> cir) {
        cir.getReturnValue().addAll(ConfigOptionWrapper.createFor(SettingsTab.OPTIONS));
    }

    /** Book buttons and commands change some of the same settings. */
    @Inject(method = "initGui", at = @At("HEAD"))
    private void stacksquing$showCurrentValues(CallbackInfo ci) {
        SettingsTab.showCurrentValues();
    }
}
