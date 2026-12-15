package dev.bloodrush.client;

import dev.bloodrush.core.Door;
import dev.bloodrush.core.DoorType;
import dev.bloodrush.core.DungeonGrid;
import dev.bloodrush.core.KeyPlanner;
import dev.bloodrush.core.KeyTracker;
import dev.bloodrush.core.RoutePlanner;
import dev.bloodrush.core.ServerGate;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

public final class BloodRushClient implements ClientModInitializer {
    private static final int SCAN_INTERVAL = 5;
    private static final int KEY_INTERVAL = 4;

    private final McWorld world = new McWorld();
    private final DungeonGrid grid = new DungeonGrid();
    private final RoutePlanner planner = new RoutePlanner(grid, world);
    private final KeyTracker keys = new KeyTracker();
    private final KeyScanner keyScanner = new KeyScanner(keys);
    private final KeyPlanner keyPlanner = new KeyPlanner(grid, world);
    private final KeyAlert keyAlert = new KeyAlert();
    private static BloodRushClient instance;
    private KeyMapping settingsKey;
    private boolean openSettings;
    private long tick;

    /** The text of /bloodrush status, for the in-game test. */
    public static String status() {
        return instance.describe();
    }

    /** For the in-game test. */
    public static void setThroughWalls(boolean on) {
        Settings.THROUGH_WALLS.set(on);
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        Settings.load();
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("bloodrush", "main"));
        settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.bloodrush.settings", InputConstants.KEY_K, category));
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> {
            keys.reset();
            reset();
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            Minecraft mc = Minecraft.getInstance();
            if (Settings.ENABLED.on() && mc.level != null && mc.player != null && allowed(mc)) render(mc, context);
        });
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            keys.onChat(message.getString());
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) -> dispatcher.register(
            ClientCommands.literal("bloodrush")
                .executes(context -> {
                    openSettings = true; // the chat closes after the command, so open it on the next tick
                    return 1;
                })
                .then(ClientCommands.literal("status").executes(context -> {
                    context.getSource().sendFeedback(Component.literal(describe()));
                    return 1;
                }))
                .then(ClientCommands.literal("key").executes(context -> {
                    Settings.KEY_PATH.set(!Settings.KEY_PATH.on());
                    context.getSource().sendFeedback(Component.literal("Key path " + (Settings.KEY_PATH.on() ? "on" : "off")));
                    return 1;
                }))
                .then(ClientCommands.literal("rescan").executes(context -> {
                    reset();
                    context.getSource().sendFeedback(Component.literal("Scanning the dungeon again"));
                    return 1;
                }))));
    }

    private void tick(Minecraft mc) {
        while (settingsKey.consumeClick()) openSettings = true;
        if (openSettings) {
            openSettings = false;
            mc.gui.setScreen(new SettingsScreen());
        }
        if (!Settings.ENABLED.on() || mc.level == null || mc.player == null || !allowed(mc)) {
            MobOutlines.set(Set.of());
            return;
        }
        tick++;
        if (tick % SCAN_INTERVAL == 0) grid.scan(world);
        planner.update(tick, mc.player.getX(), mc.player.getY(), mc.player.getZ());
        if (tick % KEY_INTERVAL == 0) {
            keyScanner.scan(mc, grid, world);
            keyAlert.update(mc, keys);
            Door door = nextLockedDoor();
            keyPlanner.update(tick, mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                door != null && keys.held(door.type()) == 0, keyScanner.targets());
            MobOutlines.set(outlined(mc));
        }
    }

    /** Every starred mob in this room and the next one. */
    private Set<Integer> outlined(Minecraft mc) {
        Set<Integer> mobs = new HashSet<>();
        if (!Settings.MOB_OUTLINES.on()) return mobs;
        for (KeyPlanner.Target target : keyScanner.targets()) {
            Entity mob = target.kind() == KeyPlanner.Kind.MOB && nearby(mc, target) ? keyScanner.mob(mc, target) : null;
            if (mob != null && (Settings.THROUGH_WALLS.on() || mc.player.hasLineOfSight(mob))) mobs.add(mob.getId());
        }
        return mobs;
    }

    private void render(Minecraft mc, LevelRenderContext context) {
        RouteRenderer renderer = new RouteRenderer();
        if (Settings.BLOOD_LINE.on()) renderer.bloodLine(planner.segments());
        if (Settings.KEY_PATH.on() && keyPlanner.segment() != null) renderer.keyPath(keyPlanner.segment());
        if (Settings.MOB_OUTLINES.on()) {
            float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
            for (KeyPlanner.Target target : keyScanner.targets()) {
                Entity entity = mc.level.getEntity(target.id());
                if (entity == null || !entity.isAlive()) continue;
                // Mobs have an outline. A box is only left for keys and for a name tag without a visible mob.
                if (target.kind() == KeyPlanner.Kind.MOB && (!nearby(mc, target) || keyScanner.mob(mc, target) != null)) continue;
                renderer.box(KeyScanner.top(entity, target.kind(), entity.getPosition(partialTick)), Settings.THROUGH_WALLS.on());
            }
        }
        renderer.draw(context);
    }

    /** In the player's room or the next one on the way to blood. */
    private boolean nearby(Minecraft mc, KeyPlanner.Target target) {
        int cell = DungeonGrid.cellAt((int) Math.floor(target.x()), (int) Math.floor(target.z()));
        int here = DungeonGrid.cellAt(mc.player.getBlockX(), mc.player.getBlockZ());
        if (cell < 0 || here < 0) return false;
        if (grid.sameRoom(cell, here)) return true;
        if (planner.route().isEmpty()) return false;
        Door door = planner.route().get(0);
        return grid.sameRoom(cell, door.cellA()) || grid.sameRoom(cell, door.cellB());
    }

    /** The next door on the way to blood that is still closed. */
    private Door nextLockedDoor() {
        for (Door door : planner.route()) if (door.isLocked() && KeyScanner.isClosed(door, world)) return door;
        return null;
    }

    private void reset() {
        grid.clear();
        planner.reset();
        keyScanner.reset();
        keyPlanner.reset();
        MobOutlines.set(Set.of());
    }

    private static boolean allowed(Minecraft mc) {
        return true;
    }

    private static String address(Minecraft mc) {
        return mc.getCurrentServer() == null ? null : mc.getCurrentServer().ip;
    }

    private static String brand(Minecraft mc) {
        return mc.getConnection() == null ? null : mc.getConnection().serverBrand();
    }

    private String describe() {
        Minecraft mc = Minecraft.getInstance();
        if (!allowed(mc)) return "Blood rush: switched off on Hypixel";
        int wither = 0;
        for (Door door : grid.doors()) if (door.type() == DoorType.WITHER) wither++;
        String text = "Blood rush: " + (Settings.ENABLED.on() ? "on" : "off") + ", " + planner.status() + ", " + grid.roomCount() + " rooms, "
            + grid.doors().size() + " doors (" + wither + " wither), server " + address(mc) + " [" + brand(mc) + "]";
        Door next = nextLockedDoor();
        KeyPlanner.Target target = keyPlanner.target();
        text += ", next locked door " + (next == null ? "none" : next.type()) + ", keys " + keys.held(DoorType.WITHER) + " wither "
            + keys.held(DoorType.BLOOD) + " blood, key path to " + (target == null ? "nothing" : target.kind()) + " ("
            + keyScanner.targets().size() + " seen), " + MobOutlines.count() + " outlined";
        if (planner.status() != RoutePlanner.Status.ROUTING || mc.player == null) return text;
        long guessed = planner.segments().stream().filter(segment -> !segment.walkable()).count();
        return text + ", " + planner.route().size() + " doors and "
            + Math.round(planner.remaining(mc.player.getX(), mc.player.getY(), mc.player.getZ())) + " blocks to blood"
            + (guessed > 0 ? ", " + guessed + " pieces without a path" : "");
    }
}
