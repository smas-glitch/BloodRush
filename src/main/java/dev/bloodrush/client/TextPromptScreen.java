package dev.bloodrush.client;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

/** A text box with Done and Cancel, for waypoint titles and pack names. */
final class TextPromptScreen extends Screen {
    private final String initial;
    private final Consumer<String> done;
    private final Screen parent;
    private EditBox box;

    TextPromptScreen(String title, String initial, Consumer<String> done) {
        this(title, initial, done, null);
    }

    TextPromptScreen(String title, String initial, Consumer<String> done, Screen parent) {
        super(Component.literal(title));
        this.initial = initial;
        this.done = done;
        this.parent = parent;
    }

    @Override
    protected void init() {
        box = new EditBox(font, width / 2 - 150, height / 2 - 10, 300, 20, title);
        box.setMaxLength(Integer.MAX_VALUE); // shared waypoint strings can be hundreds of kilobytes
        box.setValue(initial);
        addRenderableWidget(box);
        setInitialFocus(box);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> confirm()).bounds(width / 2 - 152, height / 2 + 18, 148, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(width / 2 + 4, height / 2 + 18, 148, 20).build());
    }

    private void confirm() {
        String text = box.getValue();
        minecraft.gui.setScreen(parent);
        done.accept(text);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            confirm();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, height / 2 - 26, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
