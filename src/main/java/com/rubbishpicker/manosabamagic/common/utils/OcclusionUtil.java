package com.rubbishpicker.manosabamagic.common.utils;

import com.rubbishpicker.manosabamagic.coco.CocoServiceTags;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class OcclusionUtil {
    private OcclusionUtil() {
    }

    public static boolean blocksSight(Level level, BlockPos pos, BlockState state) {
        if (state.isAir()) {
            return false;
        }
        if (state.is(CocoServiceTags.SIGHT_NON_BLOCKING)) {
            return false;
        }
        int lightBlock = state.getLightBlock(level, pos);
        return lightBlock > 0;
    }

    /**
     * Returns true if any blocking block exists on the segment (exclusive of start
     * block, inclusive of end block).
     */
    public static boolean isOccluded(Level level, Vec3 from, Vec3 to) {
        if (from.equals(to)) {
            return false;
        }

        int x = (int) Math.floor(from.x);
        int y = (int) Math.floor(from.y);
        int z = (int) Math.floor(from.z);

        int endX = (int) Math.floor(to.x);
        int endY = (int) Math.floor(to.y);
        int endZ = (int) Math.floor(to.z);

        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;

        int stepX = Integer.compare(endX, x);
        int stepY = Integer.compare(endY, y);
        int stepZ = Integer.compare(endZ, z);

        double tMaxX = stepX == 0 ? Double.POSITIVE_INFINITY : intBound(from.x, dx);
        double tMaxY = stepY == 0 ? Double.POSITIVE_INFINITY : intBound(from.y, dy);
        double tMaxZ = stepZ == 0 ? Double.POSITIVE_INFINITY : intBound(from.z, dz);

        double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : ((double) stepX) / dx;
        double tDeltaY = stepY == 0 ? Double.POSITIVE_INFINITY : ((double) stepY) / dy;
        double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : ((double) stepZ) / dz;

        // Skip start block
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, y, z);

        int maxSteps = 1 + Math.abs(endX - x) + Math.abs(endY - y) + Math.abs(endZ - z) + 256;
        for (int i = 0; i < maxSteps; i++) {
            if (x == endX && y == endY && z == endZ) {
                break;
            }

            if (tMaxX < tMaxY) {
                if (tMaxX < tMaxZ) {
                    x += stepX;
                    tMaxX += tDeltaX;
                } else {
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }
            } else {
                if (tMaxY < tMaxZ) {
                    y += stepY;
                    tMaxY += tDeltaY;
                } else {
                    z += stepZ;
                    tMaxZ += tDeltaZ;
                }
            }

            cursor.set(x, y, z);
            BlockState state = level.getBlockState(cursor);
            if (blocksSight(level, cursor, state)) {
                return true;
            }
        }

        return false;
    }

    private static double intBound(double s, double ds) {
        if (ds > 0) {
            return (Math.floor(s + 1.0) - s) / ds;
        }
        if (ds < 0) {
            return (s - Math.floor(s)) / -ds;
        }
        return Double.POSITIVE_INFINITY;
    }
}
