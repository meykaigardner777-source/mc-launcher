package dev.aetheria.client.mixin;

import dev.aetheria.client.InventoryScaleHelper;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "net.minecraft.client.gui.screens.social.EntityPortraitWidget", remap = false)
public class EntityPortraitWidgetMixin {
    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private static int aetheria$scaleEntityX1(int x1) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleInt(x1, mc.gui.screen().width) : x1;
    }

    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 1, argsOnly = true, require = 0)
    private static int aetheria$scaleEntityY1(int y1) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleInt(y1, mc.gui.screen().height) : y1;
    }

    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 2, argsOnly = true, require = 0)
    private static int aetheria$scaleEntityX2(int x2) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleInt(x2, mc.gui.screen().width) : x2;
    }

    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 3, argsOnly = true, require = 0)
    private static int aetheria$scaleEntityY2(int y2) {
        Minecraft mc = Minecraft.getInstance();
        return (InventoryScaleHelper.isInScaledRender() && mc != null && mc.gui.screen() != null) ? InventoryScaleHelper.scaleInt(y2, mc.gui.screen().height) : y2;
    }

    @ModifyVariable(method = "extractEntityInInventoryFollowsMouse", at = @At("HEAD"), ordinal = 4, argsOnly = true, require = 0)
    private static int aetheria$scaleEntityIntSize(int size) {
        return InventoryScaleHelper.isInScaledRender() ? Math.max(8, (int) Math.round(size * InventoryScaleHelper.scale())) : size;
    }
}