package dev.bloodrush.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where a look ray first hits a block, walking block by block. A port of Odin's Etherwarp.getEtherPos and
 * traverseVoxels (by Bloom, BSD 3-Clause, see LICENSE-Odin.txt). It only finds a block; it does not teleport.
 */
final class Etherwarp {
    record Hit(boolean succeeded, BlockPos pos) {}

    static final Hit NONE = new Hit(false, null);
    private static final int AIR = 1, PASSABLE = 2, OBSTRUCTS = 4, STAND_OFFSET_SHIFT = 3;
    private static int[] flags;

    private Etherwarp() {}

    static Hit find(Vec3 position, double distance, boolean returnEnd, boolean etherWarp) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || position == null) return NONE;
        double eye = mc.player.getPose() == Pose.SWIMMING ? 0.4 : mc.player.isCrouching() ? 1.27 : 1.62;
        Vec3 start = position.add(0, eye, 0);
        Vec3 end = start.add(mc.player.getLookAngle().scale(distance));
        Hit hit = traverse(mc, start, end, etherWarp);
        return hit == NONE && returnEnd ? new Hit(true, BlockPos.containing(end)) : hit;
    }

    private static Hit traverse(Minecraft mc, Vec3 start, Vec3 end, boolean etherWarp) {
        if (mc.level == null) return NONE;
        double dirX = end.x - start.x, dirY = end.y - start.y, dirZ = end.z - start.z;
        int x = (int) Math.floor(start.x), y = (int) Math.floor(start.y), z = (int) Math.floor(start.z);
        int stepX = (int) Math.signum(dirX), stepY = (int) Math.signum(dirY), stepZ = (int) Math.signum(dirZ);
        double tDeltaX = Math.abs(1.0 / dirX), tDeltaY = Math.abs(1.0 / dirY), tDeltaZ = Math.abs(1.0 / dirZ);
        double tMaxX = (stepX < 0 ? start.x - x : x + 1 - start.x) * tDeltaX;
        double tMaxY = (stepY < 0 ? start.y - y : y + 1 - start.y) * tDeltaY;
        double tMaxZ = (stepZ < 0 ? start.z - z : z + 1 - start.z) * tDeltaZ;
        int remaining = Math.abs((int) Math.floor(end.x) - x) + Math.abs((int) Math.floor(end.y) - y) + Math.abs((int) Math.floor(end.z) - z);

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (true) {
            LevelChunk chunk = mc.level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) return NONE;
            BlockState state = chunk.getBlockState(pos.set(x, y, z));
            int f = flagsOf(state);
            if (etherWarp ? (f & PASSABLE) == 0 : (f & AIR) == 0) {
                if ((f & PASSABLE) != 0) return new Hit(false, pos.immutable());
                int feetY = y + (f >>> STAND_OFFSET_SHIFT);
                return new Hit(!obstructs(chunk, x, feetY, z) && !obstructs(chunk, x, feetY + 1, z), pos.immutable());
            }
            if (remaining-- == 0) return (f & AIR) != 0 ? NONE : new Hit(false, pos.immutable());
            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                tMaxX += tDeltaX;
                x += stepX;
            } else if (tMaxY <= tMaxZ) {
                tMaxY += tDeltaY;
                y += stepY;
            } else {
                tMaxZ += tDeltaZ;
                z += stepZ;
            }
        }
    }

    private static boolean obstructs(LevelChunk chunk, int x, int y, int z) {
        return (flagsOf(chunk.getBlockState(new BlockPos(x, y, z))) & OBSTRUCTS) != 0;
    }

    private static int flagsOf(BlockState state) {
        if (flags == null) {
            flags = new int[Block.BLOCK_STATE_REGISTRY.size()];
            for (int id = 0; id < flags.length; id++) {
                BlockState s = Block.BLOCK_STATE_REGISTRY.byId(id);
                flags[id] = s == null ? 0 : compute(s);
            }
        }
        int id = Block.getId(state);
        return id >= 0 && id < flags.length ? flags[id] : 0;
    }

    private static int compute(BlockState state) {
        Block block = state.getBlock();
        VoxelShape collision = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        boolean noHitbox = block instanceof SignBlock || block instanceof AbstractBannerBlock || block instanceof TripWireHookBlock || block instanceof BasePressurePlateBlock;
        boolean passable = !noHitbox && (block instanceof ButtonBlock || block instanceof SkullBlock || block instanceof WallSkullBlock
            || block instanceof LadderBlock || block instanceof BubbleColumnBlock || block instanceof FlowerPotBlock || block instanceof PistonHeadBlock
            || block instanceof LeverBlock || block instanceof NetherWartBlock || block instanceof ComparatorBlock || block instanceof RedstoneTorchBlock
            || block instanceof RepeaterBlock || collision.isEmpty());
        boolean blocksFeet = block instanceof SkullBlock || block instanceof WallSkullBlock || block instanceof ComparatorBlock
            || block instanceof RepeaterBlock || block instanceof FlowerPotBlock || block instanceof LadderBlock;
        int standOffset = Math.max(1, (int) Math.ceil(collision.isEmpty() ? 0 : collision.max(Direction.Axis.Y)));
        return (standOffset << STAND_OFFSET_SHIFT) | (state.isAir() ? AIR : 0) | (passable ? PASSABLE : 0)
            | ((!passable && !noHitbox) || blocksFeet ? OBSTRUCTS : 0);
    }
}
