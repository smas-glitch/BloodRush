package dev.bloodrush.client;

import dev.bloodrush.core.BlockView;
import dev.bloodrush.core.DoorType;
import dev.bloodrush.core.DungeonWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Reads the loaded part of the client world. Never asks the server for anything. */
final class McWorld implements BlockView, DungeonWorld {
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

    private static ChunkAccess chunk(int x, int z) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? null : level.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
    }

    private BlockState state(int x, int y, int z) {
        ChunkAccess chunk = chunk(x, z);
        return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos.set(x, y, z));
    }

    @Override
    public boolean isLoaded(int x, int z) {
        return chunk(x, z) != null;
    }

    @Override
    public int highestY(int x, int z) {
        for (int y = 256; y > 0; y--) {
            BlockState state = state(x, y, z);
            if (!state.isAir() && state.getBlock() != Blocks.GOLD_BLOCK) return y;
        }
        return 0;
    }

    @Override
    public DoorType doorTypeAt(int x, int y, int z) {
        Block block = state(x, y, z).getBlock();
        if (block == Blocks.COAL_BLOCK) return DoorType.WITHER;
        if (block == Blocks.DYED_TERRACOTTA.red()) return DoorType.BLOOD;
        if (block == Blocks.INFESTED_CHISELED_STONE_BRICKS) return DoorType.ENTRANCE;
        return DoorType.NORMAL;
    }

    @Override
    public byte kindAt(int x, int y, int z) {
        BlockState state = state(x, y, z);
        if (state.isAir()) return EMPTY;
        if (state.getFluidState().is(FluidTags.LAVA)) return LAVA;
        VoxelShape shape = state.getCollisionShape(Minecraft.getInstance().level, pos.set(x, y, z), CollisionContext.empty());
        if (shape.isEmpty()) {
            if (state.getFluidState().is(FluidTags.WATER)) return WATER;
            return state.is(BlockTags.CLIMBABLE) ? CLIMB : EMPTY;
        }
        if (state.is(BlockTags.CLIMBABLE)) return CLIMB;
        double top = shape.max(Direction.Axis.Y);
        return top <= 0.5 ? LOW : top <= 1 ? FULL : TALL;
    }
}
