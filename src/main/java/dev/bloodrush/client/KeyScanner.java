package dev.bloodrush.client;

import dev.bloodrush.core.Door;
import dev.bloodrush.core.DoorType;
import dev.bloodrush.core.DungeonGrid;
import dev.bloodrush.core.KeyPlanner;
import dev.bloodrush.core.KeyTracker;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Finds starred mobs and dropped keys among the loaded entities, and notices keys being taken and doors opening. */
final class KeyScanner {
    private static final Set<String> MINIBOSSES = Set.of("Lost Adventurer", "Diamond Guy", "Shadow Assassin", "King Midas", "Frozen Adventurer", "Angry Archaeologist");
    private static final double TAKE_DISTANCE = 8;
    /** How far a name tag can be from the feet of its mob. */
    private static final double TAG_DISTANCE = 4;

    private record DroppedKey(DoorType type, Vec3 pos) {}

    private final KeyTracker tracker;
    private final List<KeyPlanner.Target> targets = new ArrayList<>();
    private Map<Integer, DroppedKey> keys = new HashMap<>();

    KeyScanner(KeyTracker tracker) {
        this.tracker = tracker;
    }

    void reset() {
        targets.clear();
        keys.clear();
    }

    List<KeyPlanner.Target> targets() {
        return targets;
    }

    void scan(Minecraft mc, DungeonGrid grid, McWorld world) {
        targets.clear();
        Map<Integer, DroppedKey> found = new HashMap<>();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player || !entity.isAlive()) continue;
            String name = name(entity);
            if (name == null) continue;
            DoorType key = entity instanceof Player ? null : KeyTracker.keyType(name);
            if (key != null) {
                found.put(entity.getId(), new DroppedKey(key, entity.position()));
                targets.add(target(entity, KeyPlanner.Kind.KEY));
            } else if (!(entity instanceof Player) && isStarred(name)) {
                targets.add(target(entity, KeyPlanner.Kind.MOB));
            }
        }
        for (Map.Entry<Integer, DroppedKey> old : keys.entrySet()) {
            Vec3 pos = old.getValue().pos;
            if (!found.containsKey(old.getKey()) && mc.level.players().stream().anyMatch(p -> p.position().distanceTo(pos) <= TAKE_DISTANCE)) {
                tracker.onKeyTaken(old.getValue().type);
            }
        }
        keys = found;
        for (Door door : grid.doors()) {
            if (door.isLocked() && world.isLoaded(door.x(), door.z())) tracker.onDoor(door, isClosed(door, world));
        }
    }

    static boolean isClosed(Door door, McWorld world) {
        return !world.isLoaded(door.x(), door.z()) || world.doorTypeAt(door.x(), Door.FLOOR_Y, door.z()) == door.type();
    }

    static String name(Entity entity) {
        if (entity instanceof Player player) return player.getGameProfile().name();
        if (entity.getCustomName() != null) return KeyTracker.plain(entity.getCustomName().getString());
        return entity instanceof ItemEntity item ? KeyTracker.plain(item.getItem().getHoverName().getString()) : null;
    }

    /** Only the name tag tells: minibosses without a star exist too and do not count for the key. */
    private static boolean isStarred(String name) {
        return name.contains("✯") && !name.matches(".*\\s0❤$");
    }

    /** The mob a starred name tag belongs to, or null if it is not loaded. */
    Entity mob(Minecraft mc, KeyPlanner.Target target) {
        Entity tag = mc.level.getEntity(target.id());
        if (tag == null) return null;
        if (!(tag instanceof ArmorStand)) return tag;
        // The tag is spawned right after its mob. A Withermancer's two skulls come in between (from NoammAddons, CC0).
        String name = name(tag);
        Entity before = mc.level.getEntity(tag.getId() - (name != null && name.contains("Withermancer") ? 3 : 1));
        if (before != null && isMob(mc, before) && before.distanceTo(tag) <= TAG_DISTANCE) return before;
        return mc.level.getEntities(tag, tag.getBoundingBox().inflate(0.5, 0, 0.5).expandTowards(0, -TAG_DISTANCE, 0), e -> isMob(mc, e)).stream()
            .min(Comparator.comparingDouble(e -> Math.hypot(e.getX() - tag.getX(), e.getZ() - tag.getZ()))).orElse(null);
    }

    /** Minibosses are player entities, so those are told apart from teammates. */
    private static boolean isMob(Minecraft mc, Entity entity) {
        if (entity == mc.player || !entity.isAlive() || !(entity instanceof LivingEntity) || entity instanceof ArmorStand) return false;
        return !(entity instanceof Player) || entity.getUUID().version() == 2 || MINIBOSSES.contains(name(entity).trim());
    }

    private static KeyPlanner.Target target(Entity entity, KeyPlanner.Kind kind) {
        Vec3 top = top(entity, kind, entity.position());
        return new KeyPlanner.Target(entity.getId(), kind, top.x, top.y, top.z);
    }

    /** A mob's name tag is a separate armor stand near its head. Everything else is positioned at its feet. */
    static Vec3 top(Entity entity, KeyPlanner.Kind kind, Vec3 position) {
        boolean nameTag = kind == KeyPlanner.Kind.MOB && entity instanceof ArmorStand;
        return nameTag ? position : position.add(0, entity.getBbHeight(), 0);
    }
}
