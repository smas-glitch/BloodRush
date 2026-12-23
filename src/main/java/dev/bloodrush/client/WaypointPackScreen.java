package dev.bloodrush.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Chooses which waypoint packs show and which one the editor changes. Same choices as Odin's Waypoint Pack
 * Manager, built from ordinary buttons.
 */
final class WaypointPackScreen extends Screen {
    private static final int ROW = 24, WIDTH = 340;
    private final Screen parent;
    private int scroll;
    private String status = "";

    WaypointPackScreen(Screen parent) {
        super(Component.literal("Waypoint Pack Manager"));
        this.parent = parent;
    }

    private int left() {
        return width / 2 - WIDTH / 2;
    }

    /** How many pack rows fit on the screen at once. */
    private int rows() {
        return Math.max(1, Math.min(DungeonWaypoints.packNames().size(), (height - 110) / ROW));
    }

    private int top() {
        return Math.max(6, height / 2 - (rows() * ROW + 96) / 2);
    }

    private int footer() {
        return top() + 50 + rows() * ROW + 6;
    }

    @Override
    protected void init() {
        DungeonWaypoints.ensureLoaded();
        int y = top() + 20;
        addRenderableWidget(Button.builder(Component.literal("Create Pack"), b -> minecraft.gui.setScreen(new TextPromptScreen("Create Pack", "", name -> {
            if (!name.isBlank()) report(DungeonWaypoints.createPack(name.trim()), "Created pack '" + name.trim() + "'");
        }, this))).bounds(width / 2 - 94, y, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Import"), b -> minecraft.gui.setScreen(new TextPromptScreen("Import as New Pack (empty = clipboard)", "", text -> {
            status = "§7Importing...";
            DungeonWaypoints.importPack(text, result -> {
                status = result.pack() == null ? "§c" + result.error() : "§aImported waypoints as pack '" + result.pack() + "'!";
                if (minecraft.gui.screen() == this) rebuildWidgets();
            });
        }, this))).bounds(width / 2 + 14, y, 80, 20).build()).setTooltip(Tooltip.create(Component.literal("Odin share string, JSON or an https link. Leave empty to use the clipboard.")));

        List<String> packs = DungeonWaypoints.packNames();
        scroll = Math.max(0, Math.min(scroll, packs.size() - rows()));
        WaypointConfig c = DungeonWaypoints.config();
        int listY = y + 30;
        for (int i = 0; i < Math.min(rows(), packs.size() - scroll); i++) {
            String name = packs.get(scroll + i);
            int rowY = listY + i * ROW;
            boolean on = c.selectedPacks.contains(name), editing = name.equals(c.editPack);
            addRenderableWidget(Button.builder(Component.literal(on ? "§aON" : "§7OFF"), b -> {
                DungeonWaypoints.toggleSelected(name);
                rebuildWidgets();
            }).bounds(left(), rowY, 32, 20).tooltip(Tooltip.create(Component.literal("Show this pack's waypoints"))).build());
            addRenderableWidget(Button.builder(Component.literal((editing ? "§e★ " : "§7") + name + " §8(" + DungeonWaypoints.count(name) + " wp)"), b -> {
                DungeonWaypoints.setEditPack(name);
                rebuildWidgets();
            }).bounds(left() + 36, rowY, 232, 20).tooltip(Tooltip.create(Component.literal("Edit this pack: new waypoints go here"))).build());
            addRenderableWidget(Button.builder(Component.literal("§7✎"), b -> minecraft.gui.setScreen(new TextPromptScreen("Rename Pack", name, to -> {
                if (!to.isBlank() && !to.equals(name)) report(DungeonWaypoints.renamePack(name, to.trim()), "Renamed to '" + to.trim() + "'");
            }, this))).bounds(left() + 272, rowY, 32, 20).build());
            Button delete = addRenderableWidget(Button.builder(Component.literal(packs.size() > 1 ? "§cX" : "§8X"),
                b -> report(DungeonWaypoints.deletePack(name), "Deleted '" + name + "'")).bounds(left() + 308, rowY, 32, 20).build());
            delete.active = packs.size() > 1;
        }
        int footer = footer();
        if (packs.size() > rows()) {
            addRenderableWidget(Button.builder(Component.literal("▲"), b -> { scroll--; rebuildWidgets(); }).bounds(left(), footer, 20, 20).build()).active = scroll > 0;
            addRenderableWidget(Button.builder(Component.literal("▼"), b -> { scroll++; rebuildWidgets(); }).bounds(left() + 24, footer, 20, 20).build()).active = scroll + rows() < packs.size();
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(width / 2 - 40, footer, 80, 20).build());
    }

    private void report(String error, String success) {
        status = error == null ? "§a" + success : "§c" + error;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= (int) Math.signum(scrollY);
        rebuildWidgets();
        return true;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, Component.literal("§lWaypoint Pack Manager"), width / 2, top() + 4, 0xFFFFFFFF);
        if (!status.isEmpty()) {
            int y = footer() + 26;
            for (var line : font.split(Component.literal(status), Math.min(WIDTH, width - 20))) {
                graphics.centeredText(font, line, width / 2, y, 0xFFFFFFFF);
                y += 10;
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
