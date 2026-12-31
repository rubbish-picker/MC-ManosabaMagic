package com.rubbishpicker.manosabamagic.hanna;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaFloatStatePayload;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class HannaFloatService {
    private HannaFloatService() {
    }

    // Track which Hanna players have ability active
    private static final Map<UUID, Boolean> abilityActive = new HashMap<>();

    // Track floating state
    private static class FloatState {
        boolean isFloating;
        int remainingFloatTicks;
        boolean wasOnGround;
        boolean hasGivenSlowFalling; // 是否已经给予过缓降效果
        int groundTicks; // 连续在地面的刻（ticks），用于延迟回复漂浮时长
        boolean prevSpacePressed; // 上一 tick 的空格按下状态，用于检测按键上升沿（按下事件）
        int landingWindowTicks; // 落地后的免摔时间窗口（tick），在此窗口内按空格可免摔
        boolean lastSyncedActive;
        int lastSyncedRemainingFloatTicks;
        int lastSyncedMaxFloatTicks;

        FloatState() {
            this.isFloating = false;
            this.remainingFloatTicks = Config.HANNA_SERVER.maxFloatDurationTicks.get(); // 初始化为满值
            this.wasOnGround = true;
            this.hasGivenSlowFalling = false;
            this.groundTicks = 0;
            this.prevSpacePressed = false;
            this.landingWindowTicks = 0;
            this.lastSyncedActive = false;
            this.lastSyncedRemainingFloatTicks = Integer.MIN_VALUE;
            this.lastSyncedMaxFloatTicks = Integer.MIN_VALUE;
        }
    }

    private static final Map<UUID, FloatState> floatStates = new HashMap<>();
    private static final Map<UUID, Boolean> spaceKeyPressed = new HashMap<>();

    private static int recoveryPerTick() {
        return Math.max(1, Config.HANNA_SERVER.maxFloatDurationTicks.get() / 20);
    }

    public static void clearState(Player player) {
        if (player == null) {
            return;
        }
        UUID playerId = player.getUUID();
        abilityActive.remove(playerId);
        floatStates.remove(playerId);
        spaceKeyPressed.remove(playerId);
        try {
            player.removeEffect(MobEffects.SLOW_FALLING);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.debug("Failed to clear Hanna state for {}",
                    player.getName().getString(), t);
        }
    }

    public static void setAbilityActive(Player player, boolean active) {
        abilityActive.put(player.getUUID(), active);
        FloatState state = floatStates.computeIfAbsent(player.getUUID(), k -> new FloatState());
        if (!active) {
            // Remove slow falling effect immediately when ability is deactivated
            try {
                player.removeEffect(MobEffects.SLOW_FALLING);
            } catch (Throwable t) {
                ManosabaMagic.LOGGER.debug("Failed to remove slow falling from Hanna {}",
                        player.getName().getString(), t);
            }
            // Do NOT remove floatStates - preserve remaining float time across ability
            // toggles
            // Only clear the space key state
            spaceKeyPressed.remove(player.getUUID());
            state.isFloating = false;
            state.prevSpacePressed = false;
        }
        syncFloatStateIfChanged(player, state, true);
    }

    public static boolean isAbilityActive(Player player) {
        return abilityActive.getOrDefault(player.getUUID(), false);
    }

    public static void setSpaceKeyPressed(Player player, boolean pressed) {
        spaceKeyPressed.put(player.getUUID(), pressed);
    }

    public static boolean isSpaceKeyPressed(Player player) {
        return spaceKeyPressed.getOrDefault(player.getUUID(), false);
    }

    public static boolean tryConsumeFloatTicks(ServerPlayer player, int amount) {
        if (player == null || amount <= 0 || !GenericRegistryTag.hasTag(player, "hanna")) {
            return false;
        }
        FloatState state = floatStates.computeIfAbsent(player.getUUID(), k -> new FloatState());
        if (state.remainingFloatTicks < amount) {
            syncFloatStateIfChanged(player, state, false);
            return false;
        }
        state.remainingFloatTicks -= amount;
        syncFloatStateIfChanged(player, state, false);
        return true;
    }

    static int getRemainingFloatTicksForAutomation(ServerPlayer player) {
        FloatState state = floatStates.computeIfAbsent(player.getUUID(), k -> new FloatState());
        return state.remainingFloatTicks;
    }

    static void setRemainingFloatTicksForAutomation(ServerPlayer player, int remainingTicks) {
        FloatState state = floatStates.computeIfAbsent(player.getUUID(), k -> new FloatState());
        state.remainingFloatTicks = Math.max(0,
                Math.min(remainingTicks, Config.HANNA_SERVER.maxFloatDurationTicks.get()));
        syncFloatStateIfChanged(player, state, true);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                if (!GenericRegistryTag.hasTag(player, "hanna")) {
                    continue;
                }

                FloatState state = floatStates.computeIfAbsent(player.getUUID(), k -> new FloatState());
                if (isAbilityActive(player)) {
                    handleFloating(player, state);
                } else {
                    handleInactiveResource(player, state);
                }
            }
        }
    }

    private static void handleInactiveResource(ServerPlayer player, FloatState state) {
        boolean onGround = player.onGround();
        if (onGround && !HannaHairControlService.isControlling(player)) {
            recoverOnGround(state);
            state.groundTicks = Math.min(20, state.groundTicks + 1);
        } else if (!onGround) {
            state.groundTicks = 0;
        }
        state.isFloating = false;
        state.prevSpacePressed = false;
        syncFloatStateIfChanged(player, state, false);
    }

    private static void handleFloating(ServerPlayer player, FloatState state) {
        boolean onGround = player.onGround();
        boolean spacePressed = isSpaceKeyPressed(player);

        if (onGround) {
            if (!HannaHairControlService.isControlling(player)) {
                recoverOnGround(state);
            }
            state.groundTicks = Math.min(20, state.groundTicks + 1);
        } else {
            state.groundTicks = 0;
        }

        // Detect landing moment (transition from not on ground -> on ground)
        boolean justLanded = onGround && !state.wasOnGround;
        // Detect rising edge of space key (pressed this tick, not pressed previous
        // tick)
        boolean risingEdge = spacePressed && !state.prevSpacePressed;

        // Set landing window when player just landed
        if (justLanded) {
            state.landingWindowTicks = 10; // 0.5 second window
        }

        // Decrease landing window while on ground
        if (onGround && state.landingWindowTicks > 0) {
            state.landingWindowTicks--;
        } else if (!onGround) {
            state.landingWindowTicks = 0; // Reset if airborne
        }

        state.wasOnGround = onGround;

        // If player pressed space (rising edge) within landing window, clear fall
        // distance to avoid damage
        if (risingEdge && state.landingWindowTicks > 0) {
            player.fallDistance = 0;
            state.landingWindowTicks = 0; // Consume the window
            ManosabaMagic.LOGGER.debug("Hanna {} avoided fall damage by pressing space within landing window",
                    player.getName().getString());
        }

        // update prevSpacePressed for next tick
        state.prevSpacePressed = spacePressed;
        // Determine floating / consumption behavior
        if (spacePressed && state.remainingFloatTicks > 0) {
            // Starting to float: give slow falling once for the full max duration
            if (!state.isFloating) {
                if (!state.hasGivenSlowFalling) {
                    int slowFallingDuration = Config.HANNA_SERVER.maxFloatDurationTicks.get();
                    player.addEffect(
                            new MobEffectInstance(MobEffects.SLOW_FALLING, slowFallingDuration, 0, false, false));
                    state.hasGivenSlowFalling = true;
                    ManosabaMagic.LOGGER.debug("Hanna {} started floating, gave slow falling for {} ticks",
                            player.getName().getString(), slowFallingDuration);
                }
                state.isFloating = true;
            }

            // While holding space and having time, consume float ticks and protect from
            // fall damage
            state.remainingFloatTicks--;
            player.fallDistance = 0;

            if (state.remainingFloatTicks % 20 == 0) {
                ManosabaMagic.LOGGER.debug("Hanna {} floating, remaining ticks: {}",
                        player.getName().getString(), state.remainingFloatTicks);
            }

            if (state.remainingFloatTicks <= 0) {
                state.isFloating = false;
                ManosabaMagic.LOGGER.debug("Hanna {} out of float time",
                        player.getName().getString());
            }
        } else {
            // Not holding space. If player is in air and has been given slow falling (or
            // was floating),
            // still consume remaining float ticks while in-air so the resource depletes
            // during fall.
            if (!onGround && state.remainingFloatTicks > 0 && (state.isFloating || state.hasGivenSlowFalling)) {
                state.remainingFloatTicks--;
                if (state.remainingFloatTicks % 20 == 0) {
                    ManosabaMagic.LOGGER.debug("Hanna {} airborne (not holding), remaining ticks: {}",
                            player.getName().getString(), state.remainingFloatTicks);
                }
                if (state.remainingFloatTicks <= 0) {
                    state.isFloating = false;
                    ManosabaMagic.LOGGER.debug("Hanna {} out of float time",
                            player.getName().getString());
                }
            }

            // Not actively floating this tick
            state.isFloating = false;
        }

        syncFloatStateIfChanged(player, state, false);
    }

    private static void recoverOnGround(FloatState state) {
        if (state.remainingFloatTicks < Config.HANNA_SERVER.maxFloatDurationTicks.get()) {
            state.remainingFloatTicks = Math.min(
                    Config.HANNA_SERVER.maxFloatDurationTicks.get(),
                    state.remainingFloatTicks + recoveryPerTick());
        }
        if (state.remainingFloatTicks >= Config.HANNA_SERVER.maxFloatDurationTicks.get()) {
            state.hasGivenSlowFalling = false;
        }
    }

    private static void syncFloatStateIfChanged(Player player, FloatState state, boolean force) {
        if (!(player instanceof ServerPlayer serverPlayer) || state == null) {
            return;
        }
        int maxTicks = Math.max(1, Config.HANNA_SERVER.maxFloatDurationTicks.get());
        int remaining = Math.max(0, Math.min(state.remainingFloatTicks, maxTicks));
        boolean active = isAbilityActive(player);
        if (!force
                && state.lastSyncedActive == active
                && state.lastSyncedRemainingFloatTicks == remaining
                && state.lastSyncedMaxFloatTicks == maxTicks) {
            return;
        }

        state.lastSyncedActive = active;
        state.lastSyncedRemainingFloatTicks = remaining;
        state.lastSyncedMaxFloatTicks = maxTicks;
        PacketDistributor.sendToPlayer(serverPlayer, new HannaFloatStatePayload(active, remaining, maxTicks));
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearState(event.getEntity());
    }
}
