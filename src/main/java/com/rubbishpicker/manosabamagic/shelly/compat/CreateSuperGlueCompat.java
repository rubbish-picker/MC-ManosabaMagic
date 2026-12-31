package com.rubbishpicker.manosabamagic.shelly.compat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.shelly.entity.ShellyCarriedStructureEntity.CarriedGlueBox;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;

public final class CreateSuperGlueCompat {
    private static final String SUPER_GLUE_ENTITY_CLASS =
            "com.simibubi.create.content.contraptions.glue.SuperGlueEntity";

    private static boolean resolved;
    private static boolean available;
    private static boolean warnedFailure;
    private static Method isGluedMethod;
    private static Constructor<?> glueConstructor;

    private CreateSuperGlueCompat() {
    }

    public static boolean isAvailable() {
        resolve();
        return available;
    }

    public static boolean isGlued(ServerLevel level, BlockPos pos, Direction direction, Set<Entity> cache) {
        resolve();
        if (!available) {
            return false;
        }
        try {
            return (boolean) isGluedMethod.invoke(null, level, pos, direction, cache);
        } catch (ReflectiveOperationException | RuntimeException e) {
            failOnce("isGlued", e);
            return false;
        }
    }

    public static List<CarriedGlueBox> captureAndRemove(ServerLevel level, Set<Entity> glues, BlockPos base) {
        if (glues.isEmpty()) {
            return List.of();
        }
        List<CarriedGlueBox> result = new ArrayList<>();
        for (Entity glue : glues) {
            if (glue == null || glue.isRemoved() || glue.level() != level) {
                continue;
            }
            AABB relative = glue.getBoundingBox().move(-base.getX(), -base.getY(), -base.getZ());
            if (relative.getSize() <= 1.01D) {
                continue;
            }
            result.add(new CarriedGlueBox(relative));
            glue.discard();
        }
        return result;
    }

    public static boolean spawnGlue(ServerLevel level, AABB box) {
        resolve();
        if (!available) {
            return false;
        }
        try {
            Entity glue = (Entity) glueConstructor.newInstance(level, box);
            return level.addFreshEntity(glue);
        } catch (ReflectiveOperationException | RuntimeException e) {
            failOnce("spawnGlue", e);
            return false;
        }
    }

    public static int countGlue(ServerLevel level, AABB box) {
        resolve();
        if (!available) {
            return 0;
        }
        try {
            @SuppressWarnings("unchecked")
            Class<? extends Entity> glueClass = (Class<? extends Entity>) Class.forName(SUPER_GLUE_ENTITY_CLASS);
            int count = 0;
            for (Entity glue : level.getEntitiesOfClass(glueClass, box)) {
                if (!glue.isRemoved()) {
                    count++;
                }
            }
            return count;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            failOnce("countGlue", e);
            return 0;
        }
    }

    public static int discardGlue(ServerLevel level, AABB box) {
        resolve();
        if (!available) {
            return 0;
        }
        try {
            @SuppressWarnings("unchecked")
            Class<? extends Entity> glueClass = (Class<? extends Entity>) Class.forName(SUPER_GLUE_ENTITY_CLASS);
            int count = 0;
            for (Entity glue : level.getEntitiesOfClass(glueClass, box)) {
                if (glue.isRemoved()) {
                    continue;
                }
                glue.discard();
                count++;
            }
            return count;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            failOnce("discardGlue", e);
            return 0;
        }
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            Class<?> glueClass = Class.forName(SUPER_GLUE_ENTITY_CLASS);
            isGluedMethod = glueClass.getMethod("isGlued", LevelAccessor.class, BlockPos.class,
                    Direction.class, Set.class);
            glueConstructor = glueClass.getConstructor(Level.class, AABB.class);
            available = true;
            ManosabaMagic.LOGGER.info("[ShellyStructure] Create Super Glue compat available class={}",
                    SUPER_GLUE_ENTITY_CLASS);
        } catch (ReflectiveOperationException | LinkageError e) {
            available = false;
            ManosabaMagic.LOGGER.info("[ShellyStructure] Create Super Glue compat unavailable class={} reason={}",
                    SUPER_GLUE_ENTITY_CLASS, e.getClass().getSimpleName());
        }
    }

    private static void failOnce(String operation, Throwable throwable) {
        available = false;
        if (warnedFailure) {
            return;
        }
        warnedFailure = true;
        ManosabaMagic.LOGGER.warn("[ShellyStructure] Create Super Glue compat failed operation={}",
                operation, throwable);
    }
}
