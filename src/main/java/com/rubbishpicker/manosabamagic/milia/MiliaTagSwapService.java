package com.rubbishpicker.manosabamagic.milia;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.character.CharacterRoleSyncService;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.service.GenericTagSyncService;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.milia.MiliaConfig.SwapMode;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaConsentRequestPayload;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaSwapEffectPayload;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MiliaTagSwapService {
    private MiliaTagSwapService() {
    }

    private static final HashMap<UUID, Long> COOLDOWN_END_TICKS = new HashMap<>();
    private static final Map<UUID, PendingConsent> PENDING_CONSENTS = new HashMap<>();
    private static final Map<UUID, SwapSession> ACTIVE_SESSIONS_BY_PLAYER = new HashMap<>();

    public static void clearState(Player player) {
        if (player != null) {
            UUID playerId = player.getUUID();
            COOLDOWN_END_TICKS.remove(playerId);
            PENDING_CONSENTS.entrySet().removeIf(entry -> entry.getValue().involves(playerId));
        }
    }

    public static void trySwapWithLookTarget(ServerPlayer attacker) {
        if (attacker == null || !GenericRegistryTag.hasTag(attacker, "milia")) {
            return;
        }
        long nowTick = attacker.serverLevel().getGameTime();
        if (nowTick < COOLDOWN_END_TICKS.getOrDefault(attacker.getUUID(), 0L)) {
            return;
        }

        Optional<ServerPlayer> targetOpt = findLookTargetPlayer(attacker,
                Math.max(1.0D, attacker.entityInteractionRange()));
        if (targetOpt.isEmpty()) {
            return;
        }
        ServerPlayer target = targetOpt.get();

        trySwapWithTarget(attacker, target, Config.MILIA_SERVER.swapMode.get(), true);
    }

    public static boolean trySwapWithTarget(ServerPlayer attacker, ServerPlayer target, SwapMode mode,
            boolean notifyPlayers) {
        if (attacker == null || target == null || attacker.getUUID().equals(target.getUUID())) {
            return false;
        }
        if (!GenericRegistryTag.hasTag(attacker, "milia")) {
            return false;
        }
        long nowTick = attacker.serverLevel().getGameTime();
        if (nowTick < COOLDOWN_END_TICKS.getOrDefault(attacker.getUUID(), 0L)) {
            return false;
        }

        SwapSession existing = ACTIVE_SESSIONS_BY_PLAYER.get(attacker.getUUID());
        if (existing != null && existing.other(attacker.getUUID()).map(target.getUUID()::equals).orElse(false)) {
            boolean restored = endSession(attacker.getServer(), existing, "recast", true);
            if (restored) {
                applyCooldown(attacker, nowTick);
            }
            return restored;
        }
        if (existing != null || ACTIVE_SESSIONS_BY_PLAYER.containsKey(target.getUUID())) {
            return false;
        }

        RegisterService.CharacterTag targetTag = getPlayerRoleTag(target);
        RegisterService.CharacterTag attackerTag = getPlayerRoleTag(attacker);
        if (targetTag == RegisterService.CharacterTag.NONE || attackerTag == RegisterService.CharacterTag.NONE) {
            return false;
        }

        if (mode == SwapMode.GP) {
            boolean swapped = startSession(attacker, target, attackerTag, targetTag, mode, true);
            if (swapped) {
                applyCooldown(attacker, nowTick);
            }
            return swapped;
        }

        UUID requestId = createConsentRequest(attacker, target, attackerTag, targetTag, nowTick, notifyPlayers);
        if (requestId != null) {
            applyCooldown(attacker, nowTick);
            return true;
        }
        return false;
    }

    public static boolean acceptConsent(ServerPlayer target, UUID requestId) {
        if (target == null || requestId == null) {
            return false;
        }
        PendingConsent pending = PENDING_CONSENTS.remove(requestId);
        if (pending == null || !pending.targetId().equals(target.getUUID())) {
            return false;
        }
        long nowTick = target.serverLevel().getGameTime();
        if (nowTick > pending.expiresAtTick()) {
            return false;
        }
        MinecraftServer server = target.getServer();
        if (server == null) {
            return false;
        }
        ServerPlayer caster = server.getPlayerList().getPlayer(pending.casterId());
        if (caster == null || ACTIVE_SESSIONS_BY_PLAYER.containsKey(caster.getUUID())
                || ACTIVE_SESSIONS_BY_PLAYER.containsKey(target.getUUID())) {
            return false;
        }
        if (getPlayerRoleTag(caster) != pending.casterOriginalTag()
                || getPlayerRoleTag(target) != pending.targetOriginalTag()) {
            return false;
        }
        boolean swapped = startSession(caster, target, pending.casterOriginalTag(), pending.targetOriginalTag(),
                SwapMode.RP, true);
        if (swapped) {
            caster.displayClientMessage(Component.literal("§d互换开始。"), true);
            target.displayClientMessage(Component.literal("§d互换开始。"), true);
        }
        return swapped;
    }

    public static UUID requestConsentForAutomation(ServerPlayer caster, ServerPlayer target) {
        RegisterService.CharacterTag casterTag = getPlayerRoleTag(caster);
        RegisterService.CharacterTag targetTag = getPlayerRoleTag(target);
        if (casterTag == RegisterService.CharacterTag.NONE || targetTag == RegisterService.CharacterTag.NONE) {
            return null;
        }
        return createConsentRequest(caster, target, casterTag, targetTag, caster.serverLevel().getGameTime(), false);
    }

    public static boolean acceptConsentForAutomation(ServerPlayer caster, ServerPlayer target, UUID requestId) {
        if (caster == null || target == null || requestId == null) {
            return false;
        }
        PendingConsent pending = PENDING_CONSENTS.remove(requestId);
        if (pending == null || !pending.casterId().equals(caster.getUUID())
                || !pending.targetId().equals(target.getUUID())) {
            return false;
        }
        return startSession(caster, target, pending.casterOriginalTag(), pending.targetOriginalTag(), SwapMode.RP,
                false);
    }

    public static boolean startSwapForAutomation(ServerPlayer player1, ServerPlayer player2, SwapMode mode) {
        RegisterService.CharacterTag tag1 = getPlayerRoleTag(player1);
        RegisterService.CharacterTag tag2 = getPlayerRoleTag(player2);
        if (tag1 == RegisterService.CharacterTag.NONE || tag2 == RegisterService.CharacterTag.NONE) {
            return false;
        }
        return startSession(player1, player2, tag1, tag2, mode, false);
    }

    public static boolean endSwapForAutomation(ServerPlayer player1, ServerPlayer player2) {
        if (player1 == null || player2 == null) {
            return false;
        }
        SwapSession session = ACTIVE_SESSIONS_BY_PLAYER.get(player1.getUUID());
        if (session == null || !session.involves(player2.getUUID())) {
            return false;
        }
        return endSessionDirect(player1, player2, session, "automation", false);
    }

    public static boolean hasActiveSessionForAutomation(UUID player1Id, UUID player2Id) {
        SwapSession session = ACTIVE_SESSIONS_BY_PLAYER.get(player1Id);
        return session != null && session.involves(player2Id);
    }

    public static boolean restoreAfterDeathForAutomation(ServerPlayer player1, ServerPlayer player2) {
        if (player1 == null || player2 == null) {
            return false;
        }
        SwapSession session = ACTIVE_SESSIONS_BY_PLAYER.get(player1.getUUID());
        if (session == null || session.mode() != SwapMode.RP || !session.involves(player2.getUUID())) {
            return false;
        }
        return endSessionDirect(player1, player2, session, "automation_death", false);
    }

    public static RegisterService.CharacterTag getRoleForAutomation(Player player) {
        return getPlayerRoleTag(player);
    }

    public static void clearAllForAutomation() {
        COOLDOWN_END_TICKS.clear();
        PENDING_CONSENTS.clear();
        ACTIVE_SESSIONS_BY_PLAYER.clear();
    }

    private static Optional<ServerPlayer> findLookTargetPlayer(ServerPlayer player, double reach) {
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(reach));
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0D);

        ServerPlayer closest = null;
        double closestDistance = reach;
        for (Entity entity : player.level().getEntities(player, searchBox)) {
            if (!(entity instanceof ServerPlayer target) || target.isSpectator()) {
                continue;
            }
            if (target.getUUID().equals(player.getUUID())) {
                continue;
            }

            Optional<Vec3> hitPos = target.getBoundingBox().inflate(0.3D).clip(eyePos, endPos);
            if (hitPos.isEmpty()) {
                continue;
            }

            double distance = eyePos.distanceTo(hitPos.get());
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = target;
            }
        }
        return Optional.ofNullable(closest);
    }

    private static RegisterService.CharacterTag getPlayerRoleTag(Player player) {
        if (player == null) {
            return RegisterService.CharacterTag.NONE;
        }
        return RegisterService.CharacterTag.fromPlayer(player);
    }

    private static boolean startSession(ServerPlayer player1, ServerPlayer player2,
            RegisterService.CharacterTag tag1, RegisterService.CharacterTag tag2, SwapMode mode,
            boolean broadcastEffects) {
        swapBodies(player1, player2, tag2, tag1);
        SwapSession session = new SwapSession(player1.getUUID(), player2.getUUID(), tag1, tag2, mode);
        ACTIVE_SESSIONS_BY_PLAYER.put(player1.getUUID(), session);
        ACTIVE_SESSIONS_BY_PLAYER.put(player2.getUUID(), session);

        if (broadcastEffects) {
            broadcastSwapEffect(player1, player2);
        }

        ManosabaMagic.LOGGER.debug("Milia {} swapped bodies with {}: {} <-> {} mode={}",
                player1.getName().getString(),
                player2.getName().getString(),
                tag1, tag2, mode);
        return true;
    }

    private static boolean endSession(MinecraftServer server, SwapSession session, String reason,
            boolean broadcastEffects) {
        if (server == null || session == null) {
            return false;
        }
        ServerPlayer player1 = server.getPlayerList().getPlayer(session.player1Id());
        ServerPlayer player2 = server.getPlayerList().getPlayer(session.player2Id());
        if (player1 == null || player2 == null) {
            return false;
        }
        return endSessionDirect(player1, player2, session, reason, broadcastEffects);
    }

    private static boolean endSessionDirect(ServerPlayer player1, ServerPlayer player2, SwapSession session,
            String reason, boolean broadcastEffects) {
        ACTIVE_SESSIONS_BY_PLAYER.remove(session.player1Id());
        ACTIVE_SESSIONS_BY_PLAYER.remove(session.player2Id());
        swapBodies(player1, player2, session.player1OriginalTag(), session.player2OriginalTag());

        if (broadcastEffects) {
            broadcastSwapEffect(player1, player2);
        }

        ManosabaMagic.LOGGER.debug("Milia swap session restored {} <-> {} reason={} mode={}",
                player1.getName().getString(), player2.getName().getString(), reason, session.mode());
        return true;
    }

    private static void swapBodies(ServerPlayer player1, ServerPlayer player2, RegisterService.CharacterTag tagForPlayer1,
            RegisterService.CharacterTag tagForPlayer2) {
        BodySnapshot snapshot1 = BodySnapshot.capture(player1);
        BodySnapshot snapshot2 = BodySnapshot.capture(player2);

        RegisterService.applyCharacterTag(player1, tagForPlayer1);
        RegisterService.applyCharacterTag(player2, tagForPlayer2);

        snapshot2.applyTo(player1);
        snapshot1.applyTo(player2);

        GenericTagSyncService.syncAllToPlayer(player1);
        CharacterRoleSyncService.syncPlayerRole(player1);
        GenericTagSyncService.syncAllToPlayer(player2);
        CharacterRoleSyncService.syncPlayerRole(player2);
    }

    private static UUID createConsentRequest(ServerPlayer caster, ServerPlayer target,
            RegisterService.CharacterTag casterTag, RegisterService.CharacterTag targetTag, long nowTick,
            boolean notifyPlayers) {
        if (caster == null || target == null) {
            return null;
        }
        UUID casterId = caster.getUUID();
        UUID targetId = target.getUUID();
        PENDING_CONSENTS.entrySet().removeIf(entry -> entry.getValue().involves(casterId)
                || entry.getValue().involves(targetId));

        UUID requestId = UUID.randomUUID();
        long expiresAtTick = nowTick + Config.MILIA_SERVER.consentTimeoutTicks.get();
        PENDING_CONSENTS.put(requestId,
                new PendingConsent(requestId, casterId, targetId, casterTag, targetTag, expiresAtTick));

        if (notifyPlayers) {
            PacketDistributor.sendToPlayer(target, new MiliaConsentRequestPayload(requestId, casterId,
                    caster.getName().getString(), expiresAtTick));
            caster.displayClientMessage(Component.literal("§d已向" + target.getName().getString() + "伸出手。"), true);
        }
        return requestId;
    }

    private static void applyCooldown(ServerPlayer player, long nowTick) {
        int cooldownTicks = Config.MILIA_SERVER.swapCooldownTicks.get();
        if (cooldownTicks > 0) {
            COOLDOWN_END_TICKS.put(player.getUUID(), nowTick + cooldownTicks);
        }
    }

    private static void broadcastSwapEffect(ServerPlayer player1, ServerPlayer player2) {
        MiliaSwapEffectPayload effectPayload = new MiliaSwapEffectPayload(
                player1.getUUID(), player2.getUUID());
        PacketDistributor.sendToPlayersTrackingEntity(player1, effectPayload);
        PacketDistributor.sendToPlayersTrackingEntity(player2, effectPayload);
        PacketDistributor.sendToPlayer(player1, effectPayload);
        PacketDistributor.sendToPlayer(player2, effectPayload);
    }

    private static void restoreIfRoleplaySession(ServerPlayer player, String reason) {
        if (player == null) {
            return;
        }
        SwapSession session = ACTIVE_SESSIONS_BY_PLAYER.get(player.getUUID());
        if (session == null || session.mode() != SwapMode.RP) {
            return;
        }
        endSession(player.getServer(), session, reason, true);
    }

    private static void purgeExpiredConsents(long nowTick) {
        PENDING_CONSENTS.entrySet().removeIf(entry -> nowTick > entry.getValue().expiresAtTick());
    }

    private record PendingConsent(UUID requestId, UUID casterId, UUID targetId,
            RegisterService.CharacterTag casterOriginalTag, RegisterService.CharacterTag targetOriginalTag,
            long expiresAtTick) {
        private boolean involves(UUID playerId) {
            return casterId.equals(playerId) || targetId.equals(playerId);
        }
    }

    private record SwapSession(UUID player1Id, UUID player2Id, RegisterService.CharacterTag player1OriginalTag,
            RegisterService.CharacterTag player2OriginalTag, SwapMode mode) {
        private boolean involves(UUID playerId) {
            return player1Id.equals(playerId) || player2Id.equals(playerId);
        }

        private Optional<UUID> other(UUID playerId) {
            if (player1Id.equals(playerId)) {
                return Optional.of(player2Id);
            }
            if (player2Id.equals(playerId)) {
                return Optional.of(player1Id);
            }
            return Optional.empty();
        }
    }

    private record BodySnapshot(
            Vec3 position,
            Vec3 deltaMovement,
            float yRot,
            float xRot,
            float yHeadRot,
            int witchScore,
            float health,
            float absorption,
            int foodLevel,
            float saturation,
            int airSupply,
            int fireTicks,
            boolean mayfly,
            boolean flying,
            int selectedSlot,
            int experienceLevel,
            int totalExperience,
            float experienceProgress,
            List<ItemStack> inventoryItems,
            List<ItemStack> enderItems,
            List<MobEffectInstance> effects) {

        private static BodySnapshot capture(ServerPlayer player) {
            var inventory = player.getInventory();
            List<ItemStack> inventoryItems = new ArrayList<>(inventory.getContainerSize());
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                inventoryItems.add(inventory.getItem(i).copy());
            }

            var ender = player.getEnderChestInventory();
            List<ItemStack> enderItems = new ArrayList<>(ender.getContainerSize());
            for (int i = 0; i < ender.getContainerSize(); i++) {
                enderItems.add(ender.getItem(i).copy());
            }

            List<MobEffectInstance> effects = new ArrayList<>();
            for (MobEffectInstance effect : player.getActiveEffects()) {
                effects.add(new MobEffectInstance(effect));
            }

            return new BodySnapshot(
                    player.position(),
                    player.getDeltaMovement(),
                    player.getYRot(),
                    player.getXRot(),
                    player.getYHeadRot(),
                    WitchFactorScoreboard.getScore(player),
                    player.getHealth(),
                    player.getAbsorptionAmount(),
                    player.getFoodData().getFoodLevel(),
                    player.getFoodData().getSaturationLevel(),
                    player.getAirSupply(),
                    player.getRemainingFireTicks(),
                    player.getAbilities().mayfly,
                    player.getAbilities().flying,
                    inventory.selected,
                    player.experienceLevel,
                    player.totalExperience,
                    player.experienceProgress,
                    inventoryItems,
                    enderItems,
                    effects);
        }

        private void applyTo(ServerPlayer player) {
            player.connection.teleport(position.x, position.y, position.z, yRot, xRot);
            player.setYHeadRot(yHeadRot);
            player.setDeltaMovement(deltaMovement);
            player.setHealth(Math.min(health, player.getMaxHealth()));
            player.setAbsorptionAmount(absorption);
            player.getFoodData().setFoodLevel(foodLevel);
            player.getFoodData().setSaturation(saturation);
            player.setAirSupply(airSupply);
            player.setRemainingFireTicks(fireTicks);

            var abilities = player.getAbilities();
            abilities.mayfly = mayfly;
            abilities.flying = flying;
            player.onUpdateAbilities();

            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize() && i < inventoryItems.size(); i++) {
                inventory.setItem(i, inventoryItems.get(i).copy());
            }
            inventory.selected = selectedSlot;

            var ender = player.getEnderChestInventory();
            for (int i = 0; i < ender.getContainerSize() && i < enderItems.size(); i++) {
                ender.setItem(i, enderItems.get(i).copy());
            }

            for (MobEffectInstance effect : new ArrayList<>(player.getActiveEffects())) {
                player.removeEffect(effect.getEffect());
            }
            for (MobEffectInstance effect : effects) {
                player.addEffect(new MobEffectInstance(effect));
            }

            player.experienceLevel = experienceLevel;
            player.totalExperience = totalExperience;
            player.experienceProgress = experienceProgress;
            WitchFactorScoreboard.setScore(player, witchScore);
            player.inventoryMenu.broadcastChanges();
            player.containerMenu.broadcastChanges();
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            restoreIfRoleplaySession(player, "logout");
        }
        clearState(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            restoreIfRoleplaySession(player, "death");
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer() != null) {
            purgeExpiredConsents(event.getServer().overworld().getGameTime());
        }
    }
}
