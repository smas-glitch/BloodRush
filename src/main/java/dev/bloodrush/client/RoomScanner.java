package dev.bloodrush.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.bloodrush.core.DungeonGrid;
import dev.bloodrush.core.DungeonRoom;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.slf4j.LoggerFactory;

/**
 * Recognises rooms the way Odin does (BSD 3-Clause, see LICENSE-Odin.txt): a fingerprint of the block column at
 * each cell centre is looked up in Odin's room list, then the room's rotation and corner are worked out.
 */
public final class RoomScanner {
    private record RoomInfo(String name, String type, DungeonRoom.Shape shape) {}

    /** A column with this fingerprint is not a room, so it is not reported as unknown. */
    private static final int EMPTY_CORE = -318865360;
    private static final Map<Integer, RoomInfo> CORES = loadCores();

    private final Map<String, DungeonRoom> byName = new HashMap<>();
    private final DungeonRoom[] cells = new DungeonRoom[DungeonGrid.CELLS];
    private final boolean[] scanned = new boolean[DungeonGrid.CELLS];
    private DungeonRoom current;

    public DungeonRoom current() {
        return current;
    }

    public DungeonRoom roomAt(int cell) {
        return cell < 0 ? null : cells[cell];
    }

    public void reset() {
        byName.clear();
        java.util.Arrays.fill(cells, null);
        java.util.Arrays.fill(scanned, false);
        current = null;
    }

    /** For the in-game test, which builds rooms that are not in Odin's list. */
    public static void addTestRoom(int core, String name, String shape) {
        CORES.put(core, new RoomInfo(name, "NORMAL", DungeonRoom.Shape.parse(shape)));
    }

    /** @return whether the player walked into another recognised room */
    public boolean update(Minecraft mc, boolean scan) {
        if (scan) {
            for (int cell = 0; cell < DungeonGrid.CELLS; cell++) {
                if (!scanned[cell]) scan(mc, cell);
            }
            for (DungeonRoom room : byName.values()) room.retry(RoomScanner::isBlue);
        }

        int cell = DungeonGrid.cellAt(mc.player.getBlockX(), mc.player.getBlockZ());
        if (cell < 0) {
            boolean changed = current != null;
            current = null;
            return changed;
        }
        DungeonRoom room = cells[cell];
        if (room == null) { // a room that is not in the list: its waypoints are unknown, and the last room's do not belong here
            boolean changed = current != null;
            current = null;
            return changed;
        }
        if (room == current || !room.placed()) return false;
        // Standing on the roof does not count as being in the room, except when testing in singleplayer.
        if (mc.player.getBlockY() > room.highestBlock() - 10 && !mc.hasSingleplayerServer()) return false;
        current = room;
        return true;
    }

    private void scan(Minecraft mc, int cell) {
        int x = DungeonGrid.centerX(cell), z = DungeonGrid.centerZ(cell);
        LevelChunk chunk = (LevelChunk) mc.level.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        if (chunk == null) return;
        int[] core = core(chunk, x, z);
        if (core[1] == 0) return; // nothing there yet
        scanned[cell] = true;
        RoomInfo info = CORES.get(core[0]);
        if (info == null) {
            if (core[0] != EMPTY_CORE) LoggerFactory.getLogger("bloodrush").debug("Unknown room core {} at cell {}", core[0], cell);
            return;
        }
        DungeonRoom room = byName.computeIfAbsent(info.name, n -> new DungeonRoom(info.name, info.type, info.shape));
        cells[cell] = room;
        room.addCell(cell, core[1], RoomScanner::isBlue);
    }

    /** The fingerprint and roof height of the column at a cell centre. Same as Odin's getRoomCore. */
    public static int[] core(LevelChunk chunk, int x, int z) {
        StringBuilder text = new StringBuilder(1024);
        boolean foundHighest = false;
        int highest = 0, bedrock = 0;
        for (int y = 140; y >= 12; y--) {
            BlockState state = state(chunk, x, y, z);
            Block block = state.getBlock();
            if (!foundHighest) {
                if (!state.isAir() && block != Blocks.GOLD_BLOCK) {
                    foundHighest = true;
                    highest = y;
                } else text.append('0');
            }
            if (!foundHighest) continue;
            if (state.isAir() && bedrock >= 2 && y < 69) {
                text.append("0".repeat(y - 11));
                break;
            }
            if (block == Blocks.BEDROCK) bedrock++;
            else {
                bedrock = 0;
                if (block == Blocks.OAK_PLANKS || block == Blocks.TRAPPED_CHEST || block == Blocks.CHEST) continue;
            }
            text.append(block);
        }
        return new int[]{text.toString().hashCode(), highest};
    }

    private static BlockState state(LevelChunk chunk, int x, int y, int z) {
        int index = chunk.getSectionIndex(y);
        LevelChunkSection[] sections = chunk.getSections();
        if (index >= 0 && index < sections.length && !sections[index].hasOnlyAir()) return sections[index].getBlockState(x & 15, y & 15, z & 15);
        return Blocks.AIR.defaultBlockState();
    }

    private static boolean isBlue(int x, int y, int z) {
        Minecraft mc = Minecraft.getInstance();
        LevelChunk chunk = mc.level == null ? null : (LevelChunk) mc.level.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        return chunk != null && state(chunk, x, y, z).getBlock() == Blocks.DYED_TERRACOTTA.blue();
    }

    private static Map<Integer, RoomInfo> loadCores() {
        Map<Integer, RoomInfo> map = new HashMap<>();
        try (Reader in = new InputStreamReader(RoomScanner.class.getResourceAsStream("/assets/bloodrush/rooms.json"), StandardCharsets.UTF_8)) {
            JsonArray rooms = JsonParser.parseReader(in).getAsJsonArray();
            for (JsonElement element : rooms) {
                JsonObject room = element.getAsJsonObject();
                RoomInfo info = new RoomInfo(room.get("name").getAsString(), room.get("type").getAsString(), DungeonRoom.Shape.parse(room.get("shape").getAsString()));
                for (JsonElement core : room.getAsJsonArray("cores")) map.put(core.getAsInt(), info);
            }
        } catch (Exception e) {
            LoggerFactory.getLogger("bloodrush").error("Could not read the room list", e);
        }
        return map;
    }
}
