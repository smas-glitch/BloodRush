package dev.bloodrush.client;

import dev.bloodrush.core.DoorType;
import dev.bloodrush.core.KeyTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** Big text and a sound when the team gets a key. */
final class KeyAlert {
    private int wither, blood;

    void update(Minecraft mc, KeyTracker keys) {
        int nowWither = keys.held(DoorType.WITHER), nowBlood = keys.held(DoorType.BLOOD);
        if (nowBlood > blood) show(mc, "BLOOD KEY", ChatFormatting.RED, "Open the Blood Door");
        else if (nowWither > wither) show(mc, "WITHER KEY", ChatFormatting.DARK_PURPLE, "Open the Wither Door");
        wither = nowWither;
        blood = nowBlood;
    }

    private static void show(Minecraft mc, String title, ChatFormatting color, String subtitle) {
        if (Settings.KEY_TEXT.on()) {
            mc.gui.hud.setTimes(2, 30, 8);
            mc.gui.hud.setSubtitle(Component.literal(subtitle));
            mc.gui.hud.setTitle(Component.literal(title).withStyle(color, ChatFormatting.BOLD));
        }
        if (Settings.KEY_SOUND.on()) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.4f, 1f));
    }
}
