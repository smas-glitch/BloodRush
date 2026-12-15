package dev.bloodrush.mixin;

import dev.bloodrush.client.MobOutlines;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the chosen mobs Minecraft's own glowing outline. Only changes how they are drawn. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("TAIL"))
    private void bloodrush$outline(Entity entity, EntityRenderState state, float partialTick, CallbackInfo info) {
        if (MobOutlines.contains(entity)) state.outlineColor = MobOutlines.COLOR;
    }
}
