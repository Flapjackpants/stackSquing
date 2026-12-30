package com.flapjackpants.stacksquing.mixin;

import com.flapjackpants.stacksquing.client.storage.StorageTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Red background behind needed items in an open container. */
@Mixin(SlotWidget.class)
public abstract class SlotWidgetMixin {
    @Shadow @Final private Slot slot;

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void stacksquing$markWanted(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (slot.isActive() && StorageTracker.wanted(slot)) {
            SlotWidget self = (SlotWidget) (Object) this;
            g.fill(self.getX() + 1, self.getY() + 1, self.getX() + 17, self.getY() + 17, 0xB0FF2020);
        }
    }
}
