package com.rubbishpicker.manosabamagic.nanoka;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaBlockHistoryPayload;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaCastFeedbackPayload;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaVisionTextPayload;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NanokaVisionService {
    private static final Map<UUID, Long> COOLDOWN_END_TICK = new HashMap<>();
    private static final Map<UUID, FocusState> ACTIVE_FOCUS = new HashMap<>();

    private NanokaVisionService() {
    }

    public static void handleCastRequest(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel)) {
            return;
        }
        if (!canTrigger(player)) {
            return;
        }
        castWorldgitHistory(player);
    }

    public static void clearState(net.minecraft.world.entity.player.Player player) {
        if (player == null) {
            return;
        }
        COOLDOWN_END_TICK.remove(player.getUUID());
        ACTIVE_FOCUS.remove(player.getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        tickFocus(event.getServer());
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            interruptFocus(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearState(event.getEntity());
    }

    private static void castWorldgitHistory(ServerPlayer caster) {
        Optional<BlockPos> targetOpt = findLookedBlock(caster);
        if (targetOpt.isEmpty()) {
            failAttempt(caster);
            return;
        }
        if (!rollHistoryTrigger(caster)) {
            failAttempt(caster);
            putCooldown(caster);
            return;
        }

        BlockPos target = targetOpt.get();
        WorldGitService.HistoryResult history = collectHistory(caster, target);
        if (!history.success() || history.frames().isEmpty()) {
            failAttempt(caster);
            putCooldown(caster);
            return;
        }

        PacketDistributor.sendToPlayer(caster, toBlockHistoryPayload(target, history));
        sendCastFeedback(caster, NanokaCastFeedbackPayload.TYPE_BLOCK);
        startFocus(caster, target);
        putCooldown(caster);
    }

    private static WorldGitService.HistoryResult collectHistory(ServerPlayer caster, BlockPos target) {
        return WorldGitService.collectRecentHistory(
                caster.server,
                caster.serverLevel().dimension().location(),
                target,
                Config.NANOKA_SERVER.historyRadius.get(),
                Config.NANOKA_SERVER.historyMaxCommits.get(),
                Config.NANOKA_SERVER.historyMaxEntries.get());
    }

    private static NanokaBlockHistoryPayload toBlockHistoryPayload(BlockPos target,
            WorldGitService.HistoryResult history) {
        List<NanokaBlockHistoryPayload.Frame> frames = history.frames().stream()
                .map(frame -> new NanokaBlockHistoryPayload.Frame(
                        frame.commitId(),
                        frame.createdAtMillis(),
                        frame.entries().stream()
                                .map(entry -> new NanokaBlockHistoryPayload.Entry(
                                        entry.key().pos(),
                                        entry.kind().name(),
                                        entry.before().state(),
                                        entry.after().state()))
                                .toList()))
                .toList();
        return new NanokaBlockHistoryPayload(true, target, Config.NANOKA_SERVER.historyReplayDurationTicks.get(),
                history.truncated(), frames);
    }

    private static Optional<BlockPos> findLookedBlock(ServerPlayer player) {
        double reach = Math.max(1.0D, player.blockInteractionRange());
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(reach));
        BlockHitResult hit = player.level().clip(new ClipContext(
                eye,
                end,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            return Optional.empty();
        }
        return Optional.of(hit.getBlockPos().immutable());
    }

    private static void failAttempt(ServerPlayer caster) {
        PacketDistributor.sendToPlayer(caster, new NanokaVisionTextPayload("……没有读到任何景象。"));
    }

    private static void startFocus(ServerPlayer caster, BlockPos target) {
        long now = caster.serverLevel().getGameTime();
        ACTIVE_FOCUS.put(caster.getUUID(), new FocusState(
                caster.position(),
                target.immutable(),
                now + Config.NANOKA_SERVER.focusDurationTicks.get()));
    }

    private static void tickFocus(MinecraftServer server) {
        if (server == null || ACTIVE_FOCUS.isEmpty()) {
            return;
        }
        double toleranceSqr = Math.pow(Config.NANOKA_SERVER.focusMoveTolerance.get(), 2.0D);
        Iterator<Map.Entry<UUID, FocusState>> iterator = ACTIVE_FOCUS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, FocusState> entry = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            FocusState focus = entry.getValue();
            if (player == null || player.isRemoved() || player.isDeadOrDying()) {
                iterator.remove();
                continue;
            }
            long now = player.serverLevel().getGameTime();
            if (now > focus.untilTick()) {
                iterator.remove();
                continue;
            }
            Vec3 delta = player.position().subtract(focus.startPos());
            if (delta.x * delta.x + delta.z * delta.z > toleranceSqr) {
                PacketDistributor.sendToPlayer(player, NanokaBlockHistoryPayload.clear());
                iterator.remove();
                continue;
            }
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(0.0D, Math.min(0.0D, motion.y), 0.0D);
        }
    }

    private static void interruptFocus(ServerPlayer player) {
        if (player == null) {
            return;
        }
        FocusState removed = ACTIVE_FOCUS.remove(player.getUUID());
        if (removed != null) {
            PacketDistributor.sendToPlayer(player, NanokaBlockHistoryPayload.clear());
        }
    }

    private static void putCooldown(ServerPlayer player) {
        long nowTick = player.serverLevel().getServer().getTickCount();
        COOLDOWN_END_TICK.put(player.getUUID(), nowTick + Config.NANOKA_SERVER.cooldownTicks.get());
    }

    private static boolean rollHistoryTrigger(ServerPlayer player) {
        int stage = Mth.clamp(WitchFactorScoreboard.getStage(player), 0, 5);
        int chance = Mth.clamp(
                Config.NANOKA_SERVER.historyBaseChancePercent.get()
                        + stage * Config.NANOKA_SERVER.historyChancePerStagePercent.get(),
                0,
                100);
        return player.getRandom().nextInt(100) < chance;
    }

    private static boolean canTrigger(ServerPlayer player) {
        if (!GenericRegistryTag.isEligible(player, "nanoka")) {
            return false;
        }
        long nowTick = player.serverLevel().getServer().getTickCount();
        long until = COOLDOWN_END_TICK.getOrDefault(player.getUUID(), 0L);
        if (nowTick < until) {
            return false;
        }

        ItemStack hand = player.getMainHandItem();
        if (hand.isEmpty()) {
            return true;
        }
        String triggerItem = Config.NANOKA_SERVER.triggerItem.get();
        if (triggerItem == null || triggerItem.isBlank()) {
            return false;
        }
        ResourceLocation required = ResourceLocation.tryParse(triggerItem.trim());
        if (required == null) {
            return false;
        }
        return hand.getItemHolder().unwrapKey().map(k -> k.location().equals(required)).orElse(false);
    }

    private static void sendCastFeedback(ServerPlayer player, int feedbackType) {
        PacketDistributor.sendToPlayer(player, new NanokaCastFeedbackPayload(feedbackType, 5));
    }

    @SubscribeEvent
    public static void onPlayerAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isFocused(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && isFocused(player)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer player && isFocused(player)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && isFocused(player)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer player && isFocused(player)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.getEntity() instanceof ServerPlayer player && isFocused(player)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    @SubscribeEvent
    public static void onFocusedBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && isFocused(player)) {
            event.setCanceled(true);
        }
    }

    private static boolean isFocused(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        FocusState focus = ACTIVE_FOCUS.get(player.getUUID());
        if (focus == null) {
            return false;
        }
        if (player.serverLevel().getGameTime() <= focus.untilTick()) {
            return true;
        }
        ACTIVE_FOCUS.remove(player.getUUID());
        return false;
    }

    private record FocusState(Vec3 startPos, BlockPos targetPos, long untilTick) {
    }
}
