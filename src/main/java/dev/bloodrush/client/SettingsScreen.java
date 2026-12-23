package dev.bloodrush.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class SettingsScreen extends Screen {
    private static final int WIDTH = 150, HEIGHT = 20, GAP = 4;

    SettingsScreen() {
        super(Component.literal("Blood Rush Trainer"));
    }

    private int top() {
        int rows = (Settings.values().length + 1) / 2 + 2;
        return Math.max(24, (height - rows * (HEIGHT + GAP)) / 2);
    }

    @Override
    protected void init() {
        int i = 0;
        for (Settings setting : Settings.values()) {
            int x = width / 2 + (i % 2 == 0 ? -WIDTH - GAP / 2 : GAP / 2), y = top() + i / 2 * (HEIGHT + GAP);
            addRenderableWidget(CycleButton.onOffBuilder(setting.on())
                .withTooltip(on -> Tooltip.create(Component.literal(setting.help)))
                .create(x, y, WIDTH, HEIGHT, Component.literal(setting.label), (button, on) -> setting.set(on)));
            i++;
        }
        int bottom = top() + (i + 1) / 2 * (HEIGHT + GAP) + GAP;
        addRenderableWidget(Button.builder(Component.literal("Waypoint packs..."), button -> minecraft.gui.setScreen(new WaypointPackScreen(this)))
            .bounds(width / 2 - WIDTH - GAP / 2, bottom, WIDTH, HEIGHT).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
            .bounds(width / 2 + GAP / 2, bottom, WIDTH, HEIGHT).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, top() - 16, 0xFFFFFFFF);
    }

    /** Teammates do not wait, so the game keeps running. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
