package dev.bloodrush.mixin;

import dev.bloodrush.client.DungeonWaypoints;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Right mouse button presses, for the waypoint editor and etherwarp waypoints. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void bloodrush$onButton(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (action == InputConstants.PRESS && info.button() == InputConstants.MOUSE_BUTTON_RIGHT) DungeonWaypoints.onRightClick();
    }
}
