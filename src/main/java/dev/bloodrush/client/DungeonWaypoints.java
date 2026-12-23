package dev.bloodrush.client;

import dev.bloodrush.core.DungeonRoom;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Dungeon Waypoints, ported from Odin (by Bonsai, BSD 3-Clause, see LICENSE-Odin.txt): boxes you place per room
 * that turn with the room, packs, an editor, and secret and etherwarp waypoints that hide once used.
 */
public final class DungeonWaypoints {
    /** A waypoint of the current room: the stored one and where it is in the world. */
    record Placed(Waypoint stored, BlockPos pos, AABB box) {}

    private static final List<String> DROPS = List.of(
        "Health Potion VIII Splash Potion", "Healing Potion 8 Splash Potion", "Healing Potion VIII Splash Potion", "Healing VIII Splash Potion",
        "Healing 8 Splash Potion", "Decoy", "Inflatable Jerry", "Spirit Leap", "Trap", "Training Weights", "Defuse Kit", "Dungeon Chest Key",
        "Treasure Talisman", "Revive Stone", "Architect's First Draft", "Secret Dye", "Candycomb");
    private static final Set<String> SECRET_SKULLS = Set.of("2865274b-3097-394e-8149-ec629c72d850", "fed95410-aba1-39df-9b95-1d4f361eb66e");

    private static final Map<String, Map<String, List<Waypoint>>> loaded = new LinkedHashMap<>();
    /** Room name to the waypoints of every selected pack. The objects are shared with {@link #loaded}. */
    private static final Map<String, List<Waypoint>> active = new LinkedHashMap<>();
    private static RoomScanner rooms;
    private static boolean packsLoaded;
    /** Items already counted, so a pickup is not counted again when the item then disappears. */
    private static final Set<Integer> countedItems = new java.util.HashSet<>();
    private static BlockPos lastEtherPos;
    private static long lastEtherTime;

    private DungeonWaypoints() {}

    static void init(RoomScanner scanner) {
        rooms = scanner;
    }

    static DungeonRoom room() {
        return rooms == null ? null : rooms.current();
    }

    static WaypointConfig config() {
        return WaypointConfig.get();
    }

    // ---- packs ----

    static void ensureLoaded() {
        if (packsLoaded) return;
        packsLoaded = true;
        reloadPacks();
    }

    static void reloadPacks() {
        loaded.clear();
        for (String name : WaypointPacks.list()) loaded.put(name, WaypointPacks.load(name));
        normalize();
        rebuildActive();
    }

    /** Keeps the chosen packs to ones that exist, with at least one chosen and the edit pack among them. */
    private static void normalize() {
        WaypointConfig c = config();
        List<String> names = new ArrayList<>(loaded.keySet());
        c.selectedPacks.removeIf(n -> !names.contains(n));
        if (c.selectedPacks.isEmpty() && !names.isEmpty()) c.selectedPacks.add(names.contains("default") ? "default" : names.get(0));
        if (!names.contains(c.editPack)) c.editPack = c.selectedPacks.isEmpty() ? "" : c.selectedPacks.get(0);
        if (!c.editPack.isEmpty() && !c.selectedPacks.contains(c.editPack)) c.selectedPacks.add(c.editPack);
        c.save();
    }

    static void rebuildActive() {
        active.clear();
        for (String pack : config().selectedPacks) {
            Map<String, List<Waypoint>> rooms = loaded.get(pack);
            if (rooms == null) continue;
            rooms.forEach((room, list) -> active.computeIfAbsent(room, r -> new ArrayList<>()).addAll(list));
        }
    }

    static List<String> packNames() {
        return new ArrayList<>(loaded.keySet());
    }

    static int count(String pack) {
        Map<String, List<Waypoint>> rooms = loaded.get(pack);
        return rooms == null ? 0 : rooms.values().stream().mapToInt(List::size).sum();
    }

    static void toggleSelected(String pack) {
        WaypointConfig c = config();
        if (c.selectedPacks.contains(pack)) {
            if (c.selectedPacks.size() == 1) return;
            c.selectedPacks.remove(pack);
            if (pack.equals(c.editPack)) c.editPack = c.selectedPacks.get(0);
        } else c.selectedPacks.add(pack);
        c.save();
        rebuildActive();
    }

    static void setEditPack(String pack) {
        WaypointConfig c = config();
        if (!c.selectedPacks.contains(pack)) c.selectedPacks.add(pack);
        c.editPack = pack;
        c.save();
        rebuildActive();
    }

    static String createPack(String name) {
        String error = WaypointPacks.create(name);
        if (error == null) reloadPacks();
        return error;
    }

    static String deletePack(String name) {
        String error = WaypointPacks.delete(name);
        if (error == null) reloadPacks();
        return error;
    }

    static String renamePack(String from, String to) {
        String error = WaypointPacks.rename(from, to);
        if (error != null) return error;
        WaypointConfig c = config();
        c.selectedPacks.replaceAll(n -> n.equals(from) ? to : n);
        if (c.editPack.equals(from)) c.editPack = to;
        reloadPacks();
        return null;
    }

    /** Saves the pack being edited. */
    private static void saveEditPack() {
        String pack = config().editPack;
        if (!pack.isEmpty()) WaypointPacks.save(pack, loaded.computeIfAbsent(pack, p -> new LinkedHashMap<>()));
    }

    /** Import text: an Odin share string, JSON, an https link to either, or empty for the clipboard. */
    static String importText(String input) {
        String text = input == null ? "" : input.trim();
        if (text.startsWith("https://")) {
            try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()) {
                text = client.send(HttpRequest.newBuilder(URI.create(text)).timeout(Duration.ofSeconds(15)).build(), HttpResponse.BodyHandlers.ofString()).body();
            } catch (Exception e) {
                return null;
            }
        }
        return text.trim();
    }

    /** What an import did: the new pack's name, or why it failed. */
    record ImportResult(String pack, String error) {}

    /**
     * Imports as a new pack named Imported, Imported 2, ... Empty input means the clipboard. A link is fetched off
     * the game thread. {@code done} runs on the game thread.
     */
    static void importPack(String input, java.util.function.Consumer<ImportResult> done) {
        Minecraft mc = Minecraft.getInstance();
        boolean fromClipboard = input == null || input.isBlank();
        String source = fromClipboard ? mc.keyboardHandler.getClipboard() : input.trim();
        java.util.concurrent.CompletableFuture.supplyAsync(() -> importText(source))
            .thenAccept(text -> mc.execute(() -> {
                Map<String, List<Waypoint>> pack = text == null ? null : WaypointCodec.decode(text);
                if (pack == null) {
                    done.accept(new ImportResult(null, importError(source, text, fromClipboard)));
                    return;
                }
                String name = "Imported";
                for (int i = 2; loaded.containsKey(name); i++) name = "Imported " + i;
                WaypointPacks.save(name, pack);
                reloadPacks();
                done.accept(new ImportResult(name, null));
            }));
    }

    /** Says why text could not be imported, so a string cut short by the chat box is not blamed on the clipboard. */
    private static String importError(String source, String text, boolean fromClipboard) {
        if (text == null) return "Could not download " + source;
        if (fromClipboard && text.isEmpty()) return "Your clipboard is empty. Copy the waypoint string first.";
        // Odin strings are gzip in Base64 and start with H4sI. One that does not decode was cut off on the way.
        boolean odinString = text.startsWith("H4sI");
        if (!fromClipboard && odinString) {
            return "Only " + text.length() + " characters of the string arrived: the chat box cuts long text. "
                + "Copy the string, then type /dwp import with nothing after it to read it from the clipboard.";
        }
        String where = fromClipboard ? "The clipboard (" + text.length() + " characters)" : "That text";
        if (odinString) return where + " looks like an Odin string but is incomplete or damaged. Copy all of it again.";
        return where + " is not an Odin waypoint string, waypoint JSON or an https link.";
    }

    /** The share string of the pack being edited. */
    static String exportEditPack() throws java.io.IOException {
        return WaypointCodec.encode(loaded.getOrDefault(config().editPack, Map.of()));
    }

    // ---- the current room ----

    private static List<Waypoint> activeFor(DungeonRoom room) {
        return active.getOrDefault(room.name, List.of());
    }

    private static List<Waypoint> editableFor(DungeonRoom room) {
        return loaded.computeIfAbsent(config().editPack, p -> new LinkedHashMap<>()).computeIfAbsent(room.name, r -> new ArrayList<>());
    }

    /** Waypoints of the room the player is in, placed in the world. */
    static List<Placed> placed() {
        DungeonRoom room = room();
        if (room == null) return List.of();
        List<Placed> out = new ArrayList<>();
        for (Waypoint w : activeFor(room)) {
            int[] p = room.real(w.x, w.y, w.z);
            double[] b = room.realBox(w.box);
            BlockPos pos = new BlockPos(p[0], p[1], p[2]);
            out.add(new Placed(w, pos, new AABB(b[0], b[1], b[2], b[3], b[4], b[5]).move(pos)));
        }
        return out;
    }

    static int resetCurrentRoom() {
        DungeonRoom room = room();
        if (room == null) return -1;
        List<Waypoint> list = editableFor(room);
        int removed = list.size();
        list.clear();
        rebuildActive();
        saveEditPack();
        return removed;
    }

    static void resetClicked() {
        for (List<Waypoint> list : active.values()) for (Waypoint w : list) w.clicked = false;
    }

    // ---- editor ----

    /** The block the editor points at. Same as Odin's reachPosition. */
    static BlockPos reachPosition() {
        Minecraft mc = Minecraft.getInstance();
        HitResult hit = mc.hitResult;
        if (hit == null || mc.player == null) return null;
        if (hit.getType() == HitResult.Type.MISS) return Etherwarp.find(mc.player.position(), 5.0, true, false).pos();
        return hit instanceof BlockHitResult block ? block.getBlockPos() : null;
    }

    /** The size of the next waypoint at a block, relative to that block. Same as Odin's relativeAabbAt. */
    static AABB boxAt(BlockPos pos) {
        WaypointConfig c = config();
        if (!c.useBlockSize) return new AABB(BlockPos.ZERO).inflate((c.sizeX - 1) / 2, (c.sizeY - 1) / 2, (c.sizeZ - 1) / 2);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return new AABB(BlockPos.ZERO);
        VoxelShape shape = mc.level.getBlockState(pos).getShape(mc.level, pos).singleEncompassing();
        return shape.isEmpty() ? new AABB(BlockPos.ZERO) : shape.bounds();
    }

    private static double[] array(AABB box) {
        return new double[]{box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ};
    }

    /** Right mouse button pressed with no screen open. */
    public static void onRightClick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null || !Settings.ENABLED.on() || !Settings.WAYPOINTS.on()) return;
        cacheEtherwarpTarget(mc);
        if (!Settings.WAYPOINT_EDITS.on()) return;
        DungeonRoom room = room();
        BlockPos pos = reachPosition();
        if (room == null || pos == null) return;
        int[] rel = room.relative(pos.getX(), pos.getY(), pos.getZ());
        boolean visible = placed().stream().anyMatch(p -> p.pos.equals(pos));
        List<Waypoint> editable = editableFor(room);
        boolean mine = editable.stream().anyMatch(w -> w.isAt(rel[0], rel[1], rel[2]));
        if (visible && !mine) {
            message("§eThat waypoint belongs to another active pack. Switch edit packs to change it.");
            return;
        }
        double[] box = room.relativeBox(array(boxAt(pos)));
        if (Settings.WAYPOINT_TEXT_EDIT.on() && mc.player.isCrouching()) {
            mc.gui.setScreen(new TextPromptScreen("Waypoint Name", "", text -> {
                editable.removeIf(w -> w.isAt(rel[0], rel[1], rel[2]));
                editable.add(create(rel, box, text));
                rebuildActive();
                saveEditPack();
                mc.gui.setScreen(null);
            }));
            return;
        }
        if (!editable.removeIf(w -> w.isAt(rel[0], rel[1], rel[2]))) editable.add(create(rel, box, null));
        rebuildActive();
        saveEditPack();
    }

    private static Waypoint create(int[] rel, double[] box, String title) {
        WaypointConfig c = config();
        return new Waypoint(rel[0], rel[1], rel[2], c.color(), c.filled, c.depthCheck, box, title, c.type == Waypoint.Type.NONE ? null : c.type);
    }

    /** The cycle key: next waypoint type, with its preset colour. */
    static void cycleType() {
        if (!Settings.WAYPOINT_EDITS.on()) return;
        WaypointConfig c = config();
        c.type = Waypoint.Type.values()[(c.type.ordinal() + 1) % Waypoint.Type.values().length];
        c.color = Waypoint.hex(c.presetFor(c.type));
        c.save();
        message("§aWaypoint type changed to §c" + c.type.label + "§a.");
    }

    static String describeNext() {
        WaypointConfig c = config();
        return "§fType: §5" + c.type.label + "§7, §r#" + Waypoint.hex(c.color()) + "§7, " + (c.filled ? "§2Filled" : "§3Outline")
            + "§7, " + (c.depthCheck ? "§2Depth Check" : "§cThrough Walls") + "§7, "
            + (c.useBlockSize ? "§2Block Size" : String.format("§3Size: %.2fx%.2fx%.2f", c.sizeX, c.sizeY, c.sizeZ));
    }

    static String describe(Placed p) {
        Waypoint w = p.stored;
        return "§fType: §5" + (w.type == null ? "None" : w.type.label) + "§7, §r#" + Waypoint.hex(w.color) + "§7"
            + (w.title == null ? "" : ", §fTitle: §a" + w.title + "§7") + ", " + (w.filled ? "§2Filled" : "§3Outline")
            + "§7, " + (w.depth ? "§2Depth Check" : "§cThrough Walls")
            + String.format("§7, §3Size: %.2fx%.2fx%.2f", p.box.getXsize(), p.box.getYsize(), p.box.getZsize());
    }

    // ---- secrets ----

    private static void cacheEtherwarpTarget(Minecraft mc) {
        CompoundTag data = etherwarpData(mc.player.getMainHandItem());
        if (data == null) return;
        Etherwarp.Hit hit = Etherwarp.find(mc.player.position(), 57.0 + data.getIntOr("tuned_transmission", 0), false, false);
        if (hit.succeeded() && hit.pos() != null) {
            lastEtherTime = System.currentTimeMillis();
            lastEtherPos = hit.pos();
        }
    }

    private static CompoundTag etherwarpData(ItemStack stack) {
        CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return null;
        CompoundTag tag = custom.copyTag();
        return tag.getIntOr("ethermerge", 0) == 1 || "ETHERWARP_CONDUIT".equals(tag.getStringOr("id", "")) ? tag : null;
    }

    /** The server moved the player: was it the etherwarp aimed at a waypoint? */
    public static void onTeleport(Vec3 to) {
        DungeonRoom room = room();
        if (room == null || lastEtherPos == null) return;
        if (System.currentTimeMillis() - lastEtherTime > 1000 || to.distanceTo(Vec3.atLowerCornerOf(lastEtherPos)) > 3) return;
        int[] rel = room.relative(lastEtherPos.getX(), lastEtherPos.getY(), lastEtherPos.getZ());
        for (Waypoint w : activeFor(room)) {
            if (w.isAt(rel[0], rel[1], rel[2]) && w.type == Waypoint.Type.ETHERWARP) {
                w.clicked = true;
                lastEtherPos = null;
                lastEtherTime = 0;
                return;
            }
        }
    }

    /** A bat was hurt or killed: bats are secrets. */
    public static void onBatSound(double x, double y, double z) {
        clickSecret(BlockPos.containing(x, y, z), 5);
    }

    /** An item was picked up or disappeared next to the player. */
    public static void onItemGone(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (!(entity instanceof ItemEntity item) || mc.player == null || entity.distanceTo(mc.player) > 6) return;
        String name = item.getItem().getHoverName().getString().toLowerCase();
        if (DROPS.stream().anyMatch(d -> name.contains(d.toLowerCase())) && countedItems.add(entity.getId())) clickSecret(entity.blockPosition(), 3);
    }

    /** The player right-clicked a block. */
    public static void onBlockUsed(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        BlockState state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof SkullBlock || state.getBlock() instanceof WallSkullBlock) {
            if (mc.player.getEyePosition().distanceToSqr(Vec3.atLowerCornerOf(pos)) > 23) return;
        }
        if (isSecret(mc, state, pos)) clickSecret(pos, 0);
    }

    private static boolean isSecret(Minecraft mc, BlockState state, BlockPos pos) {
        if (state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST) || state.is(Blocks.LEVER)) return true;
        if (!(state.getBlock() instanceof SkullBlock) && !(state.getBlock() instanceof WallSkullBlock)) return false;
        if (!(mc.level.getBlockEntity(pos) instanceof SkullBlockEntity skull) || skull.getOwnerProfile() == null) return false;
        var id = skull.getOwnerProfile().partialProfile().id();
        return id != null && SECRET_SKULLS.contains(id.toString());
    }

    private static void clickSecret(BlockPos pos, int distance) {
        DungeonRoom room = room();
        if (room == null || !Settings.ENABLED.on()) return;
        int[] rel = room.relative(pos.getX(), pos.getY(), pos.getZ());
        Waypoint best = null;
        long bestDistance = Long.MAX_VALUE;
        for (Waypoint w : activeFor(room)) {
            if (!w.isSecret() || w.clicked) continue;
            long dx = w.x - rel[0], dy = w.y - rel[1], dz = w.z - rel[2];
            long d = dx * dx + dy * dy + dz * dz;
            // Odin compares the squared distance with the plain distance, so this does too, to hide the same waypoints.
            if (distance == 0 ? d == 0 : d <= distance && d < bestDistance) {
                best = w;
                bestDistance = d;
                if (distance == 0) break;
            }
        }
        if (best != null) best.clicked = true;
    }

    /** A new world: everything shows again. */
    static void onWorldChange() {
        ensureLoaded();
        resetClicked();
        countedItems.clear();
        lastEtherPos = null;
        lastEtherTime = 0;
    }

    static void message(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§cBloodRush §8»§r " + text));
    }
}
