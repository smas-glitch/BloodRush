package dev.bloodrush.mixin;

import dev.bloodrush.client.DungeonWaypoints;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.sounds.SoundEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Packets that tell a secret was taken or an etherwarp happened, like Odin's SecretPickupEvent sources.
 * Each handler first runs on the network thread and then again on the game thread; only the second run counts.
 */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    @Inject(method = "handleTakeItemEntity", at = @At("HEAD"))
    private void bloodrush$takeItem(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.level == null) return;
        var entity = mc.level.getEntity(packet.getItemId());
        if (entity != null) DungeonWaypoints.onItemGone(entity);
    }

    @Inject(method = "handleSoundEvent", at = @At("HEAD"))
    private void bloodrush$sound(ClientboundSoundPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread() || packet.getVolume() != 0.1f) return;
        var sound = packet.getSound().value();
        // By name: a sound may arrive as its own copy instead of the registered one.
        if (sound.location().equals(SoundEvents.BAT_HURT.location()) || sound.location().equals(SoundEvents.BAT_DEATH.location())) {
            DungeonWaypoints.onBatSound(packet.getX(), packet.getY(), packet.getZ());
        }
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"))
    private void bloodrush$teleport(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) DungeonWaypoints.onTeleport(packet.change().position());
    }
}
