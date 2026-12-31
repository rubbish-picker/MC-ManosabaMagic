package com.rubbishpicker.manosabamagic.anan;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.mago.MagoSoundService;
import com.rubbishpicker.manosabamagic.anan.spell.AnanSpellPlan;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionBridge;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionCall;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Applies Anan's active mind-control fields.
 */
public final class AnanMindControlService {
    private static final int PUPPET_VISUAL_INTERVAL_TICKS = 4;
    private static final int CONTROL_PROMPT_INTERVAL_TICKS = 20;

    private AnanMindControlService() {
    }

    private static final class CastState {
        long lastCastTick = -1L;
    }

    private static final class ActiveField {
        final List<AnanFunctionCall> functionCalls;
        final double radius;
        final boolean affectSelf;
        final Set<UUID> targetIds;
        final Set<String> appliedOneShotCalls = new HashSet<>();
        long endTick;

        ActiveField(List<AnanFunctionCall> functionCalls, double radius, boolean affectSelf, Set<UUID> targetIds,
                long endTick) {
            this.functionCalls = functionCalls;
            this.radius = radius;
            this.affectSelf = affectSelf;
            this.targetIds = targetIds;
            this.endTick = endTick;
        }
    }

    private static final Map<UUID, CastState> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, ActiveField> ACTIVE_FIELDS = new HashMap<>();

    public static boolean tryActivate(ServerPlayer caster, AnanSpellPlan plan) {
        if (!GenericRegistryTag.hasTag(caster, "anan")) {
            ManosabaMagic.LOGGER.debug("Anan activate rejected: caster has no 'anan' tag");
            return false;
        }

        long now = caster.level().getGameTime();
        CastState castState = COOLDOWNS.computeIfAbsent(caster.getUUID(), ignored -> new CastState());
        if (!isCooldownReady(now, castState.lastCastTick, Config.ANAN_SERVER.castCooldownTicks.get())) {
            long remaining = Config.ANAN_SERVER.castCooldownTicks.get() - (now - castState.lastCastTick);
            ManosabaMagic.LOGGER.debug(
                    "Anan activate rejected: cooldown not ready (remainingTicks={})",
                    Math.max(0L, remaining));
            return false;
        }

        List<AnanFunctionCall> calls = AnanFunctionBridge.sanitizeFunctionCalls(plan.functionCalls());
        if (calls.isEmpty()) {
            ManosabaMagic.LOGGER.debug("Anan activate rejected: no callable functions after sanitize");
            return false;
        }

        castState.lastCastTick = now;

        AnanFunctionCall fieldCall = calls.getFirst();
        double radius = AnanFunctionBridge.getFieldRadius(fieldCall);
        boolean affectSelf = AnanFunctionBridge.getAffectSelf();
        long endTick = now + AnanFunctionBridge.getFieldDurationTicks(fieldCall);
        Set<UUID> initialTargets = collectInitialTargets(caster, radius, affectSelf);

        ACTIVE_FIELDS.put(caster.getUUID(), new ActiveField(calls, radius, affectSelf, initialTargets, endTick));
        return true;
    }

    public static void clearState(Player player) {
        if (player != null) {
            COOLDOWNS.remove(player.getUUID());
            ACTIVE_FIELDS.remove(player.getUUID());
            AnanInputControlState.clearState(player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE_FIELDS.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<UUID, ActiveField>> iterator = ACTIVE_FIELDS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, ActiveField> entry = iterator.next();
            UUID casterId = entry.getKey();
            ActiveField field = entry.getValue();

            ServerPlayer caster = event.getServer().getPlayerList().getPlayer(casterId);
            if (caster == null || caster.isRemoved() || caster.isDeadOrDying()) {
                iterator.remove();
                continue;
            }
            if (!GenericRegistryTag.hasTag(caster, "anan")) {
                iterator.remove();
                continue;
            }

            long now = caster.level().getGameTime();
            if (now > field.endTick) {
                iterator.remove();
                continue;
            }
            applyField(caster, field);
        }
    }

    private static void applyField(ServerPlayer caster, ActiveField field) {
        double radius = field.radius;
        Vec3 center = caster.position();
        String casterVoiceKey = MagoSoundService.resolveSpeakerVoiceKey(caster);

        Iterator<UUID> iterator = field.targetIds.iterator();
        while (iterator.hasNext()) {
            UUID targetId = iterator.next();
            Player target = caster.level().getPlayerByUUID(targetId);
            if (target == null || !canAffectTarget(caster, target, radius, field.affectSelf, casterVoiceKey)) {
                if (target == null || target.isRemoved() || target.isDeadOrDying()) {
                    iterator.remove();
                }
                continue;
            }

            for (AnanFunctionCall call : field.functionCalls) {
                if (!AnanFunctionBridge.isContinuousFunction(call.name())) {
                    String onceKey = target.getUUID() + "|" + call.name();
                    if (!field.appliedOneShotCalls.add(onceKey)) {
                        continue;
                    }
                }
                AnanFunctionBridge.applyPulse(target, caster, call);
            }
            if (hasInputControlFunction(field.functionCalls)) {
                showInputControlFeedback(caster, target);
            }
        }
    }

    private static boolean hasInputControlFunction(List<AnanFunctionCall> calls) {
        for (AnanFunctionCall call : calls) {
            if (AnanFunctionBridge.isInputControlFunction(call.name())) {
                return true;
            }
        }
        return false;
    }

    private static void showInputControlFeedback(ServerPlayer caster, Player target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }

        long now = level.getGameTime();
        if (now % PUPPET_VISUAL_INTERVAL_TICKS == 0) {
            spawnPuppetStrings(level, target);
        }
        if (target instanceof ServerPlayer serverTarget && now % CONTROL_PROMPT_INTERVAL_TICKS == 0) {
            serverTarget.displayClientMessage(Component.literal("§d细线牵住了身体。"), true);
        }
    }

    private static void spawnPuppetStrings(ServerLevel level, Player target) {
        for (Vec3 point : puppetStringPoints(target)) {
            level.sendParticles(ParticleTypes.END_ROD, point.x, point.y, point.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
    }

    private static List<Vec3> puppetStringPoints(Player target) {
        Vec3 base = target.position().add(0.0D, target.getBbHeight() + 0.25D, 0.0D);
        double topY = base.y + 1.65D;
        List<Vec3> points = new ArrayList<>(13);
        addLinePoints(points, base, new Vec3(base.x, topY, base.z), 5);
        addLinePoints(points, base.add(0.24D, -0.12D, 0.0D), new Vec3(base.x, topY - 0.25D, base.z), 4);
        addLinePoints(points, base.add(-0.24D, -0.12D, 0.0D), new Vec3(base.x, topY - 0.25D, base.z), 4);
        return points;
    }

    private static void addLinePoints(List<Vec3> points, Vec3 from, Vec3 to, int count) {
        for (int i = 0; i < count; i++) {
            double t = count <= 1 ? 1.0D : i / (double) (count - 1);
            points.add(from.lerp(to, t));
        }
    }

    static int puppetStringPointCountForAutomation(Player target) {
        return puppetStringPoints(target).size();
    }

    static boolean hasInputControlFunctionForAutomation(List<AnanFunctionCall> calls) {
        return hasInputControlFunction(calls);
    }

    private static Set<UUID> collectInitialTargets(ServerPlayer caster, double radius, boolean affectSelf) {
        Set<UUID> targetIds = new HashSet<>();
        String casterVoiceKey = MagoSoundService.resolveSpeakerVoiceKey(caster);
        Vec3 center = caster.position();
        AABB area = new AABB(center, center).inflate(radius);
        for (Player target : caster.level().getEntitiesOfClass(Player.class, area)) {
            if (canAffectTarget(caster, target, radius, affectSelf, casterVoiceKey)) {
                targetIds.add(target.getUUID());
            }
        }
        return targetIds;
    }

    private static boolean canAffectTarget(ServerPlayer caster, Player target, double radius, boolean affectSelf,
            String casterVoiceKey) {
        if (!affectSelf && target.getUUID().equals(caster.getUUID())) {
            return false;
        }
        if (target.isCreative() || target.isSpectator() || target.isInvisible()) {
            return false;
        }
        if (target.distanceToSqr(caster.position()) > radius * radius) {
            return false;
        }
        return !(target instanceof ServerPlayer listener
                && MagoSoundService.isVoiceBlockedForListener(listener, casterVoiceKey));
    }

    private static boolean isCooldownReady(long now, long lastCastTick, int cooldownTicks) {
        if (lastCastTick < 0L) {
            return true;
        }
        return now - lastCastTick >= cooldownTicks;
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID playerId = event.getEntity().getUUID();
        COOLDOWNS.remove(playerId);
        ACTIVE_FIELDS.remove(playerId);
    }
}
