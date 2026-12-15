package dev.bloodrush.core;

/** What the dungeon scanner needs to see. */
public interface DungeonWorld {
    boolean isLoaded(int x, int z);

    /** Y of the highest block in the column (gold blocks ignored), or 0 if the column is empty. */
    int highestY(int x, int z);

    DoorType doorTypeAt(int x, int y, int z);
}
