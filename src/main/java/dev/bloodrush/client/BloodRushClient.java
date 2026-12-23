package dev.bloodrush.client;

import dev.bloodrush.core.Door;
import dev.bloodrush.core.DoorType;
import dev.bloodrush.core.DungeonGrid;
import dev.bloodrush.core.KeyPlanner;
import dev.bloodrush.core.KeyTracker;
import dev.bloodrush.core.RoutePlanner;
import dev.bloodrush.core.ServerGate;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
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
    private final RoomScanner rooms = new RoomScanner();
    /** Wither and Blood doors seen open, so they are not highlighted again once out of sight. */
    private final Set<Door> openedDoors = new HashSet<>();
    private static BloodRushClient instance;
    private KeyMapping settingsKey, editKey, cycleKey;
    private boolean openSettings, openPacks;
    private long tick;

    /** The text of /bloodrush status, for the in-game test. */
    public static String status() {
        return instance.describe();
    }

    /** For the in-game test. */
    public static void setThroughWalls(boolean on) {
        Settings.THROUGH_WALLS.set(on);
    }

    /** For the in-game test. */
    public static void setWaypointEditing(boolean on) {
        Settings.WAYPOINT_EDITS.set(on);
    }

    @Override
    public void onInitializeClient() {
        instance = this;
        Settings.load();
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("bloodrush", "main"));
        settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.bloodrush.settings", InputConstants.KEY_K, category));
        editKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.bloodrush.waypoint_edits", InputConstants.UNKNOWN.getValue(), category));
        cycleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.bloodrush.waypoint_cycle", InputConstants.UNKNOWN.getValue(), category));
        DungeonWaypoints.init(rooms);
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> {
            keys.reset();
            reset();
            DungeonWaypoints.onWorldChange();
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> DungeonWaypoints.onItemGone(entity));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) DungeonWaypoints.onBlockUsed(hit.getBlockPos());
            return InteractionResult.PASS;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("bloodrush", "waypoint_editor"), (graphics, delta) -> editorHud(graphics));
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
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registries) -> {
            var dwp = dispatcher.register(waypointCommand("dwp"));
            dispatcher.register(ClientCommands.literal("dungeonwaypoints").redirect(dwp).executes(dwp.getCommand()));
        });
    }

    /** Odin's /dwp: the pack manager, and the settings of the next waypoint. */
    private com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> waypointCommand(String name) {
        return ClientCommands.literal(name)
            .executes(context -> {
                openPacks = true;
                return 1;
            })
            .then(ClientCommands.literal("fill").executes(context -> {
                WaypointConfig c = DungeonWaypoints.config();
                c.filled = !c.filled;
                c.save();
                return feedback(context, "Fill status changed to: " + c.filled);
            }))
            .then(ClientCommands.literal("size")
                .then(ClientCommands.argument("x", DoubleArgumentType.doubleArg())
                    .then(ClientCommands.argument("y", DoubleArgumentType.doubleArg())
                        .then(ClientCommands.argument("z", DoubleArgumentType.doubleArg()).executes(context -> {
                            double x = DoubleArgumentType.getDouble(context, "x"), y = DoubleArgumentType.getDouble(context, "y"), z = DoubleArgumentType.getDouble(context, "z");
                            if (x < 0.1 || x > 1 || y < 0.1 || y > 1 || z < 0.1 || z > 1) return feedback(context, "§cSize must be between 0.1 and 1.0!");
                            WaypointConfig c = DungeonWaypoints.config();
                            c.sizeX = x;
                            c.sizeY = y;
                            c.sizeZ = z;
                            c.save();
                            return feedback(context, "Size changed to: " + x + ", " + y + ", " + z);
                        })))))
            .then(ClientCommands.literal("resetsecrets").executes(context -> {
                DungeonWaypoints.resetClicked();
                return feedback(context, "§aSecrets have been reset!");
            }))
            .then(ClientCommands.literal("type").then(ClientCommands.argument("type", StringArgumentType.word())
                .suggests((context, builder) -> {
                    for (Waypoint.Type t : Waypoint.Type.values()) builder.suggest(t.name().toLowerCase(Locale.ROOT));
                    return builder.buildFuture();
                })
                .executes(context -> {
                    Waypoint.Type type;
                    try {
                        type = Waypoint.Type.valueOf(StringArgumentType.getString(context, "type").toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException e) {
                        return feedback(context, "§cUnknown type! Use none, normal, secret or etherwarp.");
                    }
                    WaypointConfig c = DungeonWaypoints.config();
                    c.type = type;
                    c.save();
                    return feedback(context, "Waypoint type changed to: " + type.label);
                })))
            .then(ClientCommands.literal("useblocksize").executes(context -> {
                WaypointConfig c = DungeonWaypoints.config();
                c.useBlockSize = !c.useBlockSize;
                c.save();
                return feedback(context, "Use block size status changed to: " + c.useBlockSize);
            }))
            .then(ClientCommands.literal("depth").executes(context -> {
                WaypointConfig c = DungeonWaypoints.config();
                c.depthCheck = !c.depthCheck;
                c.save();
                return feedback(context, "Next waypoint will be added with depth check: " + c.depthCheck);
            }))
            .then(ClientCommands.literal("color").then(ClientCommands.argument("hex", StringArgumentType.word()).executes(context -> {
                String hex = StringArgumentType.getString(context, "hex");
                if (!hex.matches("[0-9A-Fa-f]{8}")) return feedback(context, "§cColor hex not properly formatted! Use format RRGGBBAA");
                WaypointConfig c = DungeonWaypoints.config();
                c.color = hex.toUpperCase(Locale.ROOT);
                c.save();
                return feedback(context, "Color changed to: " + c.color);
            })))
            .then(ClientCommands.literal("export").executes(context -> {
                try {
                    Minecraft.getInstance().keyboardHandler.setClipboard(DungeonWaypoints.exportEditPack());
                    return feedback(context, "Wrote waypoint config to clipboard.");
                } catch (Exception e) {
                    return feedback(context, "Failed to write waypoint config to clipboard.");
                }
            }))
            .then(ClientCommands.literal("import")
                .executes(context -> importWaypoints(context, null))
                .then(ClientCommands.argument("data", StringArgumentType.greedyString())
                    .executes(context -> importWaypoints(context, StringArgumentType.getString(context, "data")))));
    }

    private static int importWaypoints(CommandContext<FabricClientCommandSource> context, String data) {
        DungeonWaypoints.importPack(data, name -> DungeonWaypoints.message(name == null
            ? "§cFailed to decode waypoints from clipboard. §fIs the data valid?"
            : "Imported waypoints as new pack '" + name + "'!" + (Settings.WAYPOINTS.on() ? "" : " §7(Make sure to turn on Dungeon waypoints)")));
        return 1;
    }

    private static int feedback(CommandContext<FabricClientCommandSource> context, String text) {
        context.getSource().sendFeedback(Component.literal("§cBloodRush §8»§r " + text));
        return 1;
    }

    /** What the editor places or points at, like Odin's Editor HUD. */
    private void editorHud(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.ENABLED.on() || !Settings.WAYPOINTS.on() || !Settings.WAYPOINT_EDITS.on() || !Settings.EDITOR_HUD.on()
            || mc.player == null || DungeonWaypoints.room() == null) return;
        BlockPos pos = DungeonWaypoints.reachPosition();
        if (pos == null) return;
        DungeonWaypoints.Placed hovered = DungeonWaypoints.placed().stream().filter(p -> p.pos().equals(pos)).findFirst().orElse(null);
        String title = "§fEditing Waypoints §8|§f " + (hovered == null ? "Placing" : "Viewing");
        String text = hovered == null ? DungeonWaypoints.describeNext() : DungeonWaypoints.describe(hovered);
        int x = graphics.guiWidth() / 2, y = 8;
        graphics.centeredText(mc.font, title, x, y, 0xFFFFFFFF);
        graphics.centeredText(mc.font, text, x, y + 10, 0xFFFFFFFF);
    }

    private void tick(Minecraft mc) {
        while (settingsKey.consumeClick()) openSettings = true;
        if (openSettings) {
            openSettings = false;
            mc.gui.setScreen(new SettingsScreen());
        }
        if (openPacks) {
            openPacks = false;
            mc.gui.setScreen(new WaypointPackScreen(null));
        }
        while (editKey.consumeClick()) {
            Settings.WAYPOINT_EDITS.set(!Settings.WAYPOINT_EDITS.on());
            DungeonWaypoints.message("Waypoint editing " + (Settings.WAYPOINT_EDITS.on() ? "§aon" : "§coff"));
        }
        while (cycleKey.consumeClick()) DungeonWaypoints.cycleType();
        if (!Settings.ENABLED.on() || mc.level == null || mc.player == null || !allowed(mc)) {
            MobOutlines.set(Set.of());
            return;
        }
        tick++;
        if (tick % SCAN_INTERVAL == 0) grid.scan(world);
        rooms.update(mc, tick % SCAN_INTERVAL == 0);
        planner.update(tick, mc.player.getX(), mc.player.getY(), mc.player.getZ());
        if (tick % KEY_INTERVAL == 0) {
            keyScanner.scan(mc, grid, world);
            for (Door door : grid.doors()) {
                if (door.isLocked() && world.isLoaded(door.x(), door.z()) && !KeyScanner.isClosed(door, world)) openedDoors.add(door);
            }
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

        BoxRenderer boxes = new BoxRenderer();
        if (Settings.DOOR_HIGHLIGHT.on()) doors(boxes);
        if (Settings.WAYPOINTS.on()) waypoints(boxes);
        if (!boxes.isEmpty()) boxes.draw(context);
    }

    /** Odin's Door Highlight, always through walls: red while locked, green when the team holds the key. */
    private void doors(BoxRenderer boxes) {
        for (Door door : grid.doors()) {
            if (!door.isLocked() || openedDoors.contains(door)) continue;
            boolean openable = keys.held(door.type()) > 0;
            AABB box = new AABB(door.x() - 1, Door.FLOOR_Y, door.z() - 1, door.x() + 2, Door.FLOOR_Y + Door.HEIGHT, door.z() + 2);
            boxes.filledOutline(box, openable ? 0xCC55FF55 : 0xCCFF5555, 3f, false);
        }
    }

    /** The current room's waypoints, their titles, and while editing a faint box where the next one would go. */
    private void waypoints(BoxRenderer boxes) {
        WaypointConfig c = DungeonWaypoints.config();
        for (DungeonWaypoints.Placed p : DungeonWaypoints.placed()) {
            Waypoint w = p.stored();
            if (w.clicked || w.color >>> 24 == 0) continue;
            boolean depth = w.depth && !Settings.WAYPOINT_NO_DEPTH.on();
            if (w.filled) boxes.filled(p.box(), w.color, depth);
            else boxes.outline(p.box(), w.color, 3f, depth);
            if (w.title != null) boxes.title(w.title, Vec3.atCenterOf(p.pos()).add(0, 0.1 * c.titleScale, 0), c.titleScale, w.depth);
        }
        if (!Settings.WAYPOINT_EDITS.on() || DungeonWaypoints.room() == null) return;
        BlockPos pos = DungeonWaypoints.reachPosition();
        if (pos == null) return;
        AABB preview = DungeonWaypoints.boxAt(pos).move(pos);
        int color = (c.color() & 0xFFFFFF) | (77 << 24);
        if (c.filled) boxes.filled(preview, color, c.depthCheck);
        else boxes.outline(preview, color, 3f, c.depthCheck);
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
        rooms.reset();
        openedDoors.clear();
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
            + keyScanner.targets().size() + " seen), " + MobOutlines.count() + " outlined, room "
            + (rooms.current() == null ? "none" : rooms.current().name + " " + rooms.current().rotation()) + ", "
            + DungeonWaypoints.placed().stream().filter(p -> !p.stored().clicked).count() + " waypoints";
        if (planner.status() != RoutePlanner.Status.ROUTING || mc.player == null) return text;
        long guessed = planner.segments().stream().filter(segment -> !segment.walkable()).count();
        return text + ", " + planner.route().size() + " doors and "
            + Math.round(planner.remaining(mc.player.getX(), mc.player.getY(), mc.player.getZ())) + " blocks to blood"
            + (guessed > 0 ? ", " + guessed + " pieces without a path" : "");
    }
}
