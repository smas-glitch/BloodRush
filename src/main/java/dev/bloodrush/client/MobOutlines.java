package dev.bloodrush.client;

import java.util.Set;
import net.minecraft.world.entity.Entity;

/** The mobs that get a white outline right now, by entity id. Read by the entity renderer. */
public final class MobOutlines {
    public static final int COLOR = 0xFFFFFFFF;
    private static Set<Integer> ids = Set.of();

    private MobOutlines() {}

    public static boolean contains(Entity entity) {
        return ids.contains(entity.getId());
    }

    /** For the in-game test. */
    public static int count() {
        return ids.size();
    }

    static void set(Set<Integer> mobs) {
        ids = mobs;
    }
}
