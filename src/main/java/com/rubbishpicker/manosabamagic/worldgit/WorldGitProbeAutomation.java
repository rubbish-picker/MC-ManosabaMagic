package com.rubbishpicker.manosabamagic.worldgit;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.meruru.MeruruWorldgitService;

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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class WorldGitProbeAutomation {
    private static final String CONTROL_FILE = "worldgit-probe-control.txt";
    private static final String DONE_FILE = "worldgit-probe-done.txt";
    private static final BlockPos PROBE_POS = new BlockPos(0, 200, 0);
    private static final BlockPos PROBE_CHEST_POS = new BlockPos(1, 200, 0);

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean cleanedBlock;
    private static boolean cleanupCommitted;
    private static boolean changedToStone;
    private static boolean stoneCommitted;
    private static boolean changedToGold;
    private static boolean goldCommitted;
    private static boolean rewound;
    private static boolean chestRewound;
    private static boolean stateRewindApplied;
    private static String stateRewindCommitId = "";
    private static int pendingAfterStateRewind;
    private static BlockState stateRewindFinalState = Blocks.AIR.defaultBlockState();
    private static volatile Thread workerThread;

    private WorldGitProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[WorldGitProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[WorldGitProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-worldgit-probe");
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
            cleanedBlock = false;
            cleanupCommitted = false;
            changedToStone = false;
            stoneCommitted = false;
            changedToGold = false;
            goldCommitted = false;
            rewound = false;
            chestRewound = false;
            stateRewindApplied = false;
            stateRewindCommitId = "";
            pendingAfterStateRewind = 0;
            stateRewindFinalState = Blocks.AIR.defaultBlockState();
            ManosabaMagic.LOGGER.info("[WorldGitProbe] phase '{}' started", phase);
        }

        int elapsed = server.getTickCount() - startedAtTick;
        if (!cleanedBlock && elapsed >= 20) {
            setProbeBlock(server.overworld(), Blocks.AIR.defaultBlockState(), "cleanup");
            cleanedBlock = true;
            return;
        }

        if (!cleanupCommitted && elapsed >= 50) {
            WorldGitService.createManualCommit(server, "worldgit-probe-cleanup");
            cleanupCommitted = true;
            return;
        }

        if (!changedToStone && elapsed >= 80) {
            setProbeBlock(server.overworld(), Blocks.STONE.defaultBlockState(), "stone");
            changedToStone = true;
            return;
        }

        if (!stoneCommitted && elapsed >= 110) {
            int pending = WorldGitService.getWorkingChangeCount(server);
            String commitId = WorldGitService.createManualCommit(server, "worldgit-probe-stone");
            stoneCommitted = true;
            ManosabaMagic.LOGGER.info("[WorldGitProbe] stone commit {} pending_before={}", commitId, pending);
            return;
        }

        if (!changedToGold && elapsed >= 140) {
            setProbeBlock(server.overworld(), Blocks.GOLD_BLOCK.defaultBlockState(), "gold");
            changedToGold = true;
            return;
        }

        if (!goldCommitted && elapsed >= 170) {
            int pending = WorldGitService.getWorkingChangeCount(server);
            String commitId = WorldGitService.createManualCommit(server, "worldgit-probe-gold");
            goldCommitted = true;
            ManosabaMagic.LOGGER.info("[WorldGitProbe] gold commit {} pending_before={}", commitId, pending);
            return;
        }

        if (!rewound && elapsed >= 200) {
            var result = MeruruWorldgitService.rewindBlockForAutomation(server.overworld(), PROBE_POS,
                    "worldgit-probe-meruru");
            pendingAfterStateRewind = WorldGitService.getWorkingChangeCount(server);
            stateRewindFinalState = server.overworld().getBlockState(PROBE_POS);
            stateRewindApplied = result.applied();
            stateRewindCommitId = result.commitId();
            rewound = true;
            return;
        }

        if (!chestRewound && elapsed >= 230) {
            ChestProbeResult chest = runChestRewindProbe(server);
            writeDone(serverRoot, stateRewindApplied, stateRewindCommitId, pendingAfterStateRewind,
                    stateRewindFinalState, chest);
            chestRewound = true;
            if (server instanceof DedicatedServer) {
                server.halt(false);
            }
        }
    }

    private static void setProbeBlock(ServerLevel level, BlockState after, String label) {
        BlockState before = level.getBlockState(PROBE_POS);
        level.setBlock(PROBE_POS, after, 3);
        ManosabaMagic.LOGGER.info("[WorldGitProbe] {} set {} from {} to {}", label, PROBE_POS, before, after);
    }

    private static ChestProbeResult runChestRewindProbe(MinecraftServer server) {
        ServerLevel level = server.overworld();
        level.setBlock(PROBE_CHEST_POS, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        WorldGitService.getWorkingChangeCount(server);
        WorldGitService.createManualCommit(server, "worldgit-probe-chest-cleanup");

        setChestSlot(level, new ItemStack(Items.DIAMOND, 7));
        WorldGitService.getWorkingChangeCount(server);
        String diamondCommit = WorldGitService.createManualCommit(server, "worldgit-probe-chest-diamond");

        setChestSlot(level, new ItemStack(Items.GOLD_INGOT, 3));
        WorldGitService.getWorkingChangeCount(server);
        String goldCommit = WorldGitService.createManualCommit(server, "worldgit-probe-chest-gold");

        var result = MeruruWorldgitService.rewindBlockForAutomation(level, PROBE_CHEST_POS,
                "worldgit-probe-meruru-chest");
        ItemStack restored = ItemStack.EMPTY;
        if (level.getBlockEntity(PROBE_CHEST_POS) instanceof Container container) {
            restored = container.getItem(0).copy();
        }
        boolean restoredDiamond = restored.is(Items.DIAMOND) && restored.getCount() == 7;
        return new ChestProbeResult(result.applied(), result.commitId(), diamondCommit, goldCommit,
                restored.getItem().builtInRegistryHolder().key().location().toString(), restored.getCount(),
                restoredDiamond);
    }

    private static void setChestSlot(ServerLevel level, ItemStack stack) {
        level.setBlock(PROBE_CHEST_POS, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(PROBE_CHEST_POS) instanceof ChestBlockEntity chest) {
            chest.setItem(0, stack.copy());
            chest.setChanged();
            WorldGitService.markBlockEntityChanged(chest);
        }
    }

    private static void writeDone(Path serverRoot, boolean rewindApplied, String rewindCommitId, int pendingAfterRewind,
            BlockState finalState, ChestProbeResult chest) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "rewind_applied=" + rewindApplied + System.lineSeparator()
                + "rewind_commit=" + rewindCommitId + System.lineSeparator()
                + "pending_after_rewind=" + pendingAfterRewind + System.lineSeparator()
                + "final_state=" + finalState + System.lineSeparator()
                + "chest_rewind_applied=" + chest.rewindApplied() + System.lineSeparator()
                + "chest_rewind_commit=" + chest.rewindCommitId() + System.lineSeparator()
                + "chest_diamond_commit=" + chest.diamondCommitId() + System.lineSeparator()
                + "chest_gold_commit=" + chest.goldCommitId() + System.lineSeparator()
                + "chest_item=" + chest.itemId() + System.lineSeparator()
                + "chest_count=" + chest.count() + System.lineSeparator()
                + "chest_restored_diamond=" + chest.restoredDiamond() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[WorldGitProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[WorldGitProbe] failed to write done file", t);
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
        cleanedBlock = false;
        cleanupCommitted = false;
        changedToStone = false;
        stoneCommitted = false;
        changedToGold = false;
        goldCommitted = false;
        rewound = false;
        chestRewound = false;
        stateRewindApplied = false;
        stateRewindCommitId = "";
        pendingAfterStateRewind = 0;
        stateRewindFinalState = Blocks.AIR.defaultBlockState();
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private record ChestProbeResult(boolean rewindApplied, String rewindCommitId, String diamondCommitId,
            String goldCommitId, String itemId, int count, boolean restoredDiamond) {
    }
}
