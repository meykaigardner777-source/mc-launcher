package dev.aetheria.client.mixin;

import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
    @Inject(method = "shouldShowName", at = @At("HEAD"), cancellable = true, require = 0)
    private void aetheria$suppressVanillaPlayerNametag(Entity entity, double distSq, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player p) {
            ClientConfig cfg = ClientConfig.get();
            Minecraft mc = Minecraft.getInstance();
            boolean isSelf = mc != null && p == mc.player;
            if (cfg.getBool("vis_nametags", false)
                    || (isSelf && cfg.getBool("nt_self_hide", false))
                    || (!isSelf && cfg.getBool("nt_hide_others", false))) {
                cir.setReturnValue(Boolean.FALSE);
            }
        }
    }

    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true, require = 0)
    private void aetheria$rewriteVanillaNametag(Entity entity, CallbackInfoReturnable<Component> cir) {
        if (entity instanceof Player p && cir.getReturnValue() != null) {
            Minecraft mc = Minecraft.getInstance();
            String selfName = (mc != null && mc.getUser() != null) ? mc.getUser().getName() : "";
            String realName = p.getName().getString();
            String disp = ClientState.resolveDisplayName(realName, selfName);
            if (!disp.equals(realName)) {
                ClientConfig cfg = ClientConfig.get();
                boolean isSelf = !selfName.isEmpty() && realName.equalsIgnoreCase(selfName);
                if (isSelf && cfg.getBool("nt_self_custom", false)) {
                    int col = ClientState.parseHexColor(cfg.getString("nt_self_color", "#ffffff"), 0xFFFFFFFF) & 0x00FFFFFF;
                    cir.setReturnValue(Component.literal(disp).withStyle(s -> s.withColor(col)));
                } else {
                    cir.setReturnValue(Component.literal(disp));
                }
            }
        }
    }
}