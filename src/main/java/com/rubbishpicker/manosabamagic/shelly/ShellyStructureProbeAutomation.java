package com.rubbishpicker.manosabamagic.shelly;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.shelly.compat.CreateSuperGlueCompat;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class ShellyStructureProbeAutomation {
    private static final String CONTROL_FILE = "shelly-structure-probe-control.txt";
    private static final String DONE_FILE = "shelly-structure-probe-done.txt";
    private static final GameProfile PROBE_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000f009"), "ShellyProbe");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static BlockPos origin;
    private static BlockPos landing;
    private static boolean pickupStarted;
    private static boolean originCleared;
    private static boolean released;
    private static boolean createCompatAvailable;
    private static boolean originalGlueSpawned;
    private static String pickupSource;
    private static int pickupGlueBoxes;
    private static boolean completed;
    private static volatile Thread workerThread;

    private ShellyStructureProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[ShellyStructureProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[ShellyStructureProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-shelly-structure-probe");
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
            pickupStarted = false;
            originCleared = false;
            released = false;
            createCompatAvailable = false;
            originalGlueSpawned = false;
            pickupSource = "";
            pickupGlueBoxes = 0;
            completed = false;
            origin = null;
            landing = null;
            ManosabaMagic.LOGGER.info("[ShellyStructureProbe] phase '{}' started", phase);
        }
        int elapsed = server.getTickCount() - startedAtTick;
        ServerLevel level = server.overworld();
        FakePlayer probe = FakePlayerFactory.get(level, PROBE_PROFILE);

        if (!pickupStarted && elapsed >= 20) {
            prepareScene(level, probe);
            pickupStarted = ShellyAbilityService.startStructureCarryForAutomation(probe);
            pickupSource = ShellyAbilityService.carriedStructureSourceForAutomation(probe);
            pickupGlueBoxes = ShellyAbilityService.carriedStructureGlueBoxCountForAutomation(probe);
            originCleared = origin != null
                    && level.getBlockState(origin).isAir()
                    && level.getBlockState(origin.above()).isAir();
            return;
        }

        if (pickupStarted && !released && elapsed >= 30) {
            released = ShellyAbilityService.releaseStructureForAutomation(probe);
            return;
        }

        if (!completed && elapsed >= 180) {
            ProbeResult result = evaluate(level, probe);
            writeDone(serverRoot, result);
            completed = true;
            ShellyAbilityService.clearState(probe);
            cleanup(level);
            if (server instanceof DedicatedServer) {
                server.halt(false);
            }
        }
    }

    private static void prepareScene(ServerLevel level, FakePlayer probe) {
        int groundY = 200;
        origin = new BlockPos(20, groundY + 7, 20);
        landing = new BlockPos(origin.getX(), groundY + 1, origin.getZ());
        cleanup(level);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlock(new BlockPos(origin.getX() + dx, groundY, origin.getZ() + dz),
                        Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        level.setBlock(landing, Blocks.SHORT_GRASS.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(origin, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(origin) instanceof ChestBlockEntity chest) {
            chest.setItem(0, new ItemStack(Items.DIAMOND, 7));
            chest.setChanged();
        }
        level.setBlock(origin.above(), Blocks.GOLD_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        createCompatAvailable = CreateSuperGlueCompat.isAvailable();
        originalGlueSpawned = CreateSuperGlueCompat.spawnGlue(level,
                new AABB(origin.getX(), origin.getY(), origin.getZ(),
                        origin.getX() + 1.0D, origin.getY() + 2.0D, origin.getZ() + 1.0D));
        probe.moveTo(origin.getX() + 0.5D, origin.getY() + 1.0D, origin.getZ() - 5.0D, 0.0F, 0.0F);
        RegisterService.applyCharacterTag(probe, RegisterService.CharacterTag.SHELLY);
        probe.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(origin));
    }

    private static ProbeResult evaluate(ServerLevel level, FakePlayer probe) {
        boolean stillCarrying = ShellyAbilityService.hasCarriedStructureForAutomation(probe);
        BlockPos chestPos = findChest(level);
        boolean landedAsBlock = chestPos != null && level.getBlockState(chestPos.above()).is(Blocks.GOLD_BLOCK);
        boolean replaceableOverwritten = landing != null && chestPos != null && chestPos.equals(landing);
        boolean glueRestored = !createCompatAvailable || chestPos != null
                && CreateSuperGlueCompat.countGlue(level, new AABB(chestPos).inflate(1.0D)) > 0;
        boolean nbtRestored = false;
        if (chestPos != null && level.getBlockEntity(chestPos) instanceof Container container) {
            ItemStack stack = container.getItem(0);
            nbtRestored = stack.is(Items.DIAMOND) && stack.getCount() == 7;
        }
        return new ProbeResult(pickupStarted, originCleared, released, !stillCarrying, landedAsBlock,
                replaceableOverwritten, nbtRestored, createCompatAvailable, originalGlueSpawned, pickupSource,
                pickupGlueBoxes, glueRestored);
    }

    private static BlockPos findChest(ServerLevel level) {
        if (landing == null) {
            return null;
        }
        for (int y = landing.getY() - 1; y <= landing.getY() + 4; y++) {
            BlockPos pos = new BlockPos(landing.getX(), y, landing.getZ());
            if (level.getBlockState(pos).is(Blocks.CHEST)) {
                return pos;
            }
        }
        return null;
    }

    private static void cleanup(ServerLevel level) {
        if (origin == null && landing == null) {
            return;
        }
        BlockPos center = origin != null ? origin : landing;
        int minY = 198;
        int maxY = 212;
        CreateSuperGlueCompat.discardGlue(level, new AABB(center.getX() - 4.0D, minY, center.getZ() - 4.0D,
                center.getX() + 5.0D, maxY + 1.0D, center.getZ() + 5.0D));
        for (int x = center.getX() - 3; x <= center.getX() + 3; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = center.getZ() - 3; z <= center.getZ() + 3; z++) {
                    level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        }
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "pickup_started=" + result.pickupStarted() + System.lineSeparator()
                + "origin_cleared=" + result.originCleared() + System.lineSeparator()
                + "released=" + result.released() + System.lineSeparator()
                + "carried_entity_cleared=" + result.carriedEntityCleared() + System.lineSeparator()
                + "landed_as_block=" + result.landedAsBlock() + System.lineSeparator()
                + "replaceable_overwritten=" + result.replaceableOverwritten() + System.lineSeparator()
                + "block_entity_nbt_restored=" + result.blockEntityNbtRestored() + System.lineSeparator()
                + "create_compat_available=" + result.createCompatAvailable() + System.lineSeparator()
                + "original_glue_spawned=" + result.originalGlueSpawned() + System.lineSeparator()
                + "pickup_source=" + result.pickupSource() + System.lineSeparator()
                + "pickup_glue_boxes=" + result.pickupGlueBoxes() + System.lineSeparator()
                + "glue_restored=" + result.glueRestored() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[ShellyStructureProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[ShellyStructureProbe] failed to write done file", t);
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
        pickupStarted = false;
        originCleared = false;
        released = false;
        createCompatAvailable = false;
        originalGlueSpawned = false;
        pickupSource = "";
        pickupGlueBoxes = 0;
        completed = false;
        origin = null;
        landing = null;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private record ProbeResult(boolean pickupStarted, boolean originCleared, boolean released,
            boolean carriedEntityCleared, boolean landedAsBlock, boolean replaceableOverwritten,
            boolean blockEntityNbtRestored, boolean createCompatAvailable, boolean originalGlueSpawned,
            String pickupSource, int pickupGlueBoxes, boolean glueRestored) {
    }
}
