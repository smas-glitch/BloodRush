package dev.bloodrush.core;

/** The few facts about the world the routing logic needs, so it can be tested without Minecraft. */
public interface BlockView {
    byte EMPTY = 0;
    /** Something to stand on that is at most half a block tall: slabs, carpets, skulls. */
    byte LOW = 1;
    byte FULL = 2;
    /** Taller than a block: fences and walls. */
    byte TALL = 3;
    byte WATER = 4;
    byte LAVA = 5;
    byte CLIMB = 6;

    byte kindAt(int x, int y, int z);
}
