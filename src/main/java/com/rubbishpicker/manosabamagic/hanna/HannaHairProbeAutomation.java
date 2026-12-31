package com.rubbishpicker.manosabamagic.hanna;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.registry.ModBlocks;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class HannaHairProbeAutomation {
    private static final String CONTROL_FILE = "hanna-hair-probe-control.txt";
    private static final String DONE_FILE = "hanna-hair-probe-done.txt";
    private static final GameProfile PROBE_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000f004"), "HannaProbe");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private HannaHairProbeAutomation() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        startWorker(event.getServer());
    }

    private static void startWorker(MinecraftServer server) {
        if (server == null) {
            return;
        }
        Thread existing = workerThread;
        if (existing != null && existing.isAlive()) {
            return;
        }
        Path serverRoot = getServerRoot(server);
        Thread worker = new Thread(() -> {
            ManosabaMagic.LOGGER.info("[HannaHairProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[HannaHairProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-hanna-hair-probe");
        worker.setDaemon(true);
        workerThread = worker;
        worker.start();
    }

    private static void tick(MinecraftServer server) {
        Path serverRoot = getServerRoot(server);
        Path control = serverRoot.resolve(CONTROL_FILE);
        if (!Files.isRegularFile(control)) {
            reset();
            return;
        }
        String phase = readPhase(control);
        if (!"start".equals(phase)) {
            return;
        }
        if (!phase.equals(activePhase)) {
            activePhase = phase;
            startedAtTick = server.getTickCount();
            completed = false;
            ManosabaMagic.LOGGER.info("[HannaHairProbe] phase '{}' started", phase);
        }
        if (completed || server.getTickCount() - startedAtTick < 20) {
            return;
        }

        ProbeResult result = runProbe(server.overworld());
        writeDone(serverRoot, result);
        completed = true;
        if (server instanceof DedicatedServer) {
            server.halt(false);
        }
    }

    private static ProbeResult runProbe(ServerLevel level) {
        FakePlayer probe = FakePlayerFactory.get(level, PROBE_PROFILE);
        prepareProbe(probe, level);

        int maxResource = Config.HANNA_SERVER.maxFloatDurationTicks.get();
        int bindCost = Config.HANNA_SERVER.hairBindCostTicks.get();
        int lookGraceTicks = Config.HANNA_SERVER.hairBindLookGraceTicks.get();

        BlockPos blockPos = new BlockPos(0, level.getMinBuildHeight() + 5, 0);
        level.setBlock(blockPos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(blockPos, Blocks.DIRT.defaultBlockState(), 3);
        lookAt(probe, Vec3.atCenterOf(blockPos));

        HannaFloatService.setRemainingFloatTicksForAutomation(probe, maxResource);
        HannaHairControlService.toggleBlock(probe, blockPos);
        long blockStart = HannaHairControlService.pendingBindStartedTickForAutomation(probe);
        HannaHairControlService.tickPendingBindForAutomation(probe,
                blockStart + Config.HANNA_SERVER.hairBlockBindTicks.get() - 1L);
        boolean blockPendingBeforeComplete = HannaHairControlService.hasPendingBindForAutomation(probe);
        boolean blockActiveBeforeComplete = HannaHairControlService.hasActiveControlForAutomation(probe);
        HannaHairControlService.tickPendingBindForAutomation(probe,
                blockStart + Config.HANNA_SERVER.hairBlockBindTicks.get());
        boolean blockActiveAfterComplete = HannaHairControlService.hasActiveControlForAutomation(probe);
        int blockResourceAfterSuccess = HannaFloatService.getRemainingFloatTicksForAutomation(probe);
        HannaHairControlService.clearState(probe, true);

        ArmorStand movingTarget = spawnTarget(level, 3.5D, level.getMinBuildHeight() + 4.0D, 0.5D);
        lookAt(probe, movingTarget);
        HannaFloatService.setRemainingFloatTicksForAutomation(probe, maxResource);
        HannaHairControlService.toggleEntity(probe, movingTarget.getId());
        long movingStart = HannaHairControlService.pendingBindStartedTickForAutomation(probe);
        movingTarget.setPos(movingTarget.getX() + 1.0D, movingTarget.getY(), movingTarget.getZ());
        HannaHairControlService.tickPendingBindForAutomation(probe, movingStart + 1L);
        boolean movedEntityPendingAfterMove = HannaHairControlService.hasPendingBindForAutomation(probe);
        int movedEntityResourceAfterCancel = HannaFloatService.getRemainingFloatTicksForAutomation(probe);
        movingTarget.discard();

        ArmorStand offTarget = spawnTarget(level, 3.5D, level.getMinBuildHeight() + 4.0D, 0.5D);
        lookAt(probe, offTarget);
        HannaFloatService.setRemainingFloatTicksForAutomation(probe, maxResource);
        HannaHairControlService.toggleEntity(probe, offTarget.getId());
        long offTargetStart = HannaHairControlService.pendingBindStartedTickForAutomation(probe);
        lookAt(probe, new Vec3(-8.0D, level.getMinBuildHeight() + 4.0D, -8.0D));
        for (int i = 1; i <= lookGraceTicks; i++) {
            HannaHairControlService.tickPendingBindForAutomation(probe, offTargetStart + i);
        }
        boolean offTargetPendingWithinGrace = HannaHairControlService.hasPendingBindForAutomation(probe);
        HannaHairControlService.tickPendingBindForAutomation(probe, offTargetStart + lookGraceTicks + 1L);
        boolean offTargetPendingAfterGrace = HannaHairControlService.hasPendingBindForAutomation(probe);
        int offTargetResourceAfterCancel = HannaFloatService.getRemainingFloatTicksForAutomation(probe);
        offTarget.discard();

        ArmorStand stillTarget = spawnTarget(level, 3.5D, level.getMinBuildHeight() + 4.0D, 0.5D);
        lookAt(probe, stillTarget);
        HannaFloatService.setRemainingFloatTicksForAutomation(probe, maxResource);
        HannaHairControlService.toggleEntity(probe, stillTarget.getId());
        long stillStart = HannaHairControlService.pendingBindStartedTickForAutomation(probe);
        HannaHairControlService.tickPendingBindForAutomation(probe,
                stillStart + Config.HANNA_SERVER.hairEntityBindTicks.get());
        boolean stillEntityActiveAfterComplete = HannaHairControlService.hasActiveControlForAutomation(probe);
        int stillEntityResourceAfterSuccess = HannaFloatService.getRemainingFloatTicksForAutomation(probe);
        HannaHairControlService.clearState(probe, true);
        stillTarget.discard();
        level.setBlock(blockPos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(blockPos.below(), Blocks.AIR.defaultBlockState(), 3);

        return new ProbeResult(blockPendingBeforeComplete, blockActiveBeforeComplete, blockActiveAfterComplete,
                blockResourceAfterSuccess, movedEntityPendingAfterMove, movedEntityResourceAfterCancel,
                offTargetPendingWithinGrace, offTargetPendingAfterGrace, offTargetResourceAfterCancel,
                stillEntityActiveAfterComplete, stillEntityResourceAfterSuccess, maxResource, bindCost,
                lookGraceTicks);
    }

    private static void prepareProbe(FakePlayer probe, ServerLevel level) {
        HannaHairControlService.clearState(probe, true);
        HannaFloatService.clearState(probe);
        RegisterService.applyCharacterTag(probe, RegisterService.CharacterTag.HANNA);
        probe.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModBlocks.HANNA_HAIR.get()));
        probe.moveTo(0.5D, level.getMinBuildHeight() + 4.0D, -3.5D, 0.0F, 0.0F);
    }

    private static ArmorStand spawnTarget(ServerLevel level, double x, double y, double z) {
        ArmorStand target = new ArmorStand(level, x, y, z);
        target.setNoGravity(true);
        level.addFreshEntity(target);
        return target;
    }

    private static void lookAt(FakePlayer probe, ArmorStand target) {
        probe.lookAt(EntityAnchorArgument.Anchor.EYES, target, EntityAnchorArgument.Anchor.EYES);
    }

    private static void lookAt(FakePlayer probe, Vec3 target) {
        probe.lookAt(EntityAnchorArgument.Anchor.EYES, target);
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "block_pending_before_complete=" + result.blockPendingBeforeComplete() + System.lineSeparator()
                + "block_active_before_complete=" + result.blockActiveBeforeComplete() + System.lineSeparator()
                + "block_active_after_complete=" + result.blockActiveAfterComplete() + System.lineSeparator()
                + "block_resource_after_success=" + result.blockResourceAfterSuccess() + System.lineSeparator()
                + "moved_entity_pending_after_move=" + result.movedEntityPendingAfterMove() + System.lineSeparator()
                + "moved_entity_resource_after_cancel=" + result.movedEntityResourceAfterCancel()
                + System.lineSeparator()
                + "off_target_pending_within_grace=" + result.offTargetPendingWithinGrace() + System.lineSeparator()
                + "off_target_pending_after_grace=" + result.offTargetPendingAfterGrace() + System.lineSeparator()
                + "off_target_resource_after_cancel=" + result.offTargetResourceAfterCancel()
                + System.lineSeparator()
                + "still_entity_active_after_complete=" + result.stillEntityActiveAfterComplete()
                + System.lineSeparator()
                + "still_entity_resource_after_success=" + result.stillEntityResourceAfterSuccess()
                + System.lineSeparator()
                + "max_resource=" + result.maxResource() + System.lineSeparator()
                + "bind_cost=" + result.bindCost() + System.lineSeparator()
                + "look_grace_ticks=" + result.lookGraceTicks() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[HannaHairProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[HannaHairProbe] failed to write done file", t);
        }
    }

    private static Path getServerRoot(MinecraftServer server) {
        Path worldRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        Path parent = worldRoot.getParent();
        return parent != null ? parent : worldRoot;
    }

    private static String readPhase(Path control) {
        try {
            String text = Files.readString(control, StandardCharsets.UTF_8);
            if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
                text = text.substring(1);
            }
            return text.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private static void reset() {
        activePhase = "";
        startedAtTick = -1;
        completed = false;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private record ProbeResult(boolean blockPendingBeforeComplete, boolean blockActiveBeforeComplete,
            boolean blockActiveAfterComplete, int blockResourceAfterSuccess, boolean movedEntityPendingAfterMove,
            int movedEntityResourceAfterCancel, boolean offTargetPendingWithinGrace,
            boolean offTargetPendingAfterGrace, int offTargetResourceAfterCancel,
            boolean stillEntityActiveAfterComplete, int stillEntityResourceAfterSuccess, int maxResource,
            int bindCost, int lookGraceTicks) {
    }
}
