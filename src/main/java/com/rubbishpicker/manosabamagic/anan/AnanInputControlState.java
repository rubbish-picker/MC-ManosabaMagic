package com.rubbishpicker.manosabamagic.anan;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class AnanInputControlState {
    private static final Map<UUID, Long> PREVENT_ATTACK_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> PREVENT_INTERACTION_UNTIL = new HashMap<>();

    private AnanInputControlState() {
    }

    public static void preventAttack(Player target, long untilTick) {
        if (target == null || target.isCreative() || target.isSpectator()) {
            return;
        }
        PREVENT_ATTACK_UNTIL.merge(target.getUUID(), untilTick, Math::max);
    }

    public static void preventInteraction(Player target, long untilTick) {
        if (target == null || target.isCreative() || target.isSpectator()) {
            return;
        }
        PREVENT_INTERACTION_UNTIL.merge(target.getUUID(), untilTick, Math::max);
    }

    public static void clearState(Player player) {
        if (player == null) {
            return;
        }
        PREVENT_ATTACK_UNTIL.remove(player.getUUID());
        PREVENT_INTERACTION_UNTIL.remove(player.getUUID());
    }

    public static boolean isAttackPreventedForAutomation(Player player) {
        return isAttackPrevented(player);
    }

    public static boolean isInteractionPreventedForAutomation(Player player) {
        return isInteractionPrevented(player);
    }

    private static boolean isAttackPrevented(Player player) {
        return isActive(player, PREVENT_ATTACK_UNTIL);
    }

    private static boolean isInteractionPrevented(Player player) {
        return isActive(player, PREVENT_INTERACTION_UNTIL);
    }

    private static boolean isActive(Player player, Map<UUID, Long> map) {
        if (player == null || player.isCreative() || player.isSpectator()) {
            return false;
        }
        Long untilTick = map.get(player.getUUID());
        if (untilTick == null) {
            return false;
        }
        long now = player.level().getGameTime();
        if (now <= untilTick) {
            return true;
        }
        map.remove(player.getUUID());
        return false;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (var level : event.getServer().getAllLevels()) {
            long now = level.getGameTime();
            pruneExpired(PREVENT_ATTACK_UNTIL, now);
            pruneExpired(PREVENT_INTERACTION_UNTIL, now);
        }
    }

    private static void pruneExpired(Map<UUID, Long> map, long now) {
        Iterator<Map.Entry<UUID, Long>> iterator = map.entrySet().iterator();
        while (iterator.hasNext()) {
            if (now > iterator.next().getValue()) {
                iterator.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerAttack(AttackEntityEvent event) {
        if (!event.isCanceled() && isAttackPrevented(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (isInteractionPrevented(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (isInteractionPrevented(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (isInteractionPrevented(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (isInteractionPrevented(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (isInteractionPrevented(event.getEntity())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (isInteractionPrevented(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearState(event.getEntity());
    }
}
