package com.rubbishpicker.manosabamagic.anan.tool;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.anan.AnanInputControlState;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Middle layer for all Anan-usable functions and parameter handling.
 */
public final class AnanFunctionBridge {
    public static final String FN_APPLY_SLOW_FIELD = "apply_slow_field";
    public static final String FN_APPLY_NAUSEA_FIELD = "apply_nausea_field";
    public static final String FN_APPLY_BLINDNESS_FIELD = "apply_blindness_field";
    public static final String FN_APPLY_WEAKNESS_FIELD = "apply_weakness_field";
    public static final String FN_APPLY_PUSH_FIELD = "apply_push_field";
    public static final String FN_APPLY_PULL_FIELD = "apply_pull_field";
    public static final String FN_APPLY_EXTINGUISH_FIELD = "apply_extinguish_field";
    public static final String FN_APPLY_DISPEL_NEGATIVE_FIELD = "apply_dispel_negative_field";
    public static final String FN_APPLY_DISPEL_POSITIVE_FIELD = "apply_dispel_positive_field";
    public static final String FN_FORCE_WALK_FORWARD = "force_walk_forward";
    public static final String FN_FORCE_STOP_MOVING = "force_stop_moving";
    public static final String FN_FORCE_LOOK_AT_CASTER = "force_look_at_caster";
    public static final String FN_FORCE_LOOK_DIRECTION = "force_look_direction";
    public static final String FN_FORCE_JUMP = "force_jump";
    public static final String FN_PREVENT_ATTACK = "prevent_attack";
    public static final String FN_PREVENT_INTERACTION = "prevent_interaction";

    private static final String ARG_FIELD_RADIUS = "field_radius";
    private static final String ARG_FIELD_DURATION_TICKS = "field_duration_ticks";
    private static final String ARG_SLOWNESS_AMP = "slowness_amp";
    private static final String ARG_NAUSEA_AMP = "nausea_amp";
    private static final String ARG_WEAKNESS_AMP = "weakness_amp";
    private static final String ARG_HORIZONTAL_STRENGTH = "horizontal_strength";
    private static final String ARG_VERTICAL_BOOST = "vertical_boost";
    private static final String ARG_MAX_REMOVE_COUNT = "max_remove_count";
    private static final String ARG_MOVE_SPEED = "move_speed";
    private static final String ARG_LOOK_YAW = "look_yaw";
    private static final String ARG_LOOK_PITCH = "look_pitch";

    private static final Set<String> BASE_FIELD_ARGS = Set.of(
            ARG_FIELD_RADIUS,
            ARG_FIELD_DURATION_TICKS);
    private static final Set<String> PUSH_PULL_ALLOWED_ARGS = Set.of(
            ARG_FIELD_RADIUS,
            ARG_FIELD_DURATION_TICKS,
            ARG_HORIZONTAL_STRENGTH,
            ARG_VERTICAL_BOOST);
    private static final Set<String> SLOW_ALLOWED_ARGS = Set.of(
            ARG_FIELD_RADIUS,
            ARG_FIELD_DURATION_TICKS,
            ARG_SLOWNESS_AMP);
    private static final Set<String> NAUSEA_ALLOWED_ARGS = Set.of(
            ARG_FIELD_RADIUS,
            ARG_FIELD_DURATION_TICKS,
            ARG_NAUSEA_AMP);
    private static final Set<String> BLINDNESS_ALLOWED_ARGS = BASE_FIELD_ARGS;
    private static final Set<String> WEAKNESS_ALLOWED_ARGS = Set.of(
            ARG_FIELD_RADIUS,
            ARG_FIELD_DURATION_TICKS,
            ARG_WEAKNESS_AMP);
    private static final Set<String> DISPEL_ALLOWED_ARGS = Set.of(
            ARG_FIELD_RADIUS,
            ARG_FIELD_DURATION_TICKS,
            ARG_MAX_REMOVE_COUNT);
    private static final Set<String> MOVE_ALLOWED_ARGS = Set.of(
            ARG_FIELD_RADIUS,
            ARG_FIELD_DURATION_TICKS,
            ARG_MOVE_SPEED);
    private static final Set<String> LOOK_DIRECTION_ALLOWED_ARGS = Set.of(
            ARG_FIELD_RADIUS,
            ARG_FIELD_DURATION_TICKS,
            ARG_LOOK_YAW,
            ARG_LOOK_PITCH);

    private static final List<AnanFunctionDefinition> AVAILABLE_FUNCTIONS = List.of(
            new AnanFunctionDefinition(
                    FN_APPLY_SLOW_FIELD,
                    "Apply slowness in area.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.",
                            ARG_SLOWNESS_AMP, "Slowness amplifier 0..4. Optional.")),
            new AnanFunctionDefinition(
                    FN_APPLY_NAUSEA_FIELD,
                    "Apply nausea in area.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.",
                            ARG_NAUSEA_AMP, "Nausea amplifier 0..2. Optional.")),
            new AnanFunctionDefinition(
                    FN_APPLY_BLINDNESS_FIELD,
                    "Apply blindness in area.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.")),
            new AnanFunctionDefinition(
                    FN_APPLY_WEAKNESS_FIELD,
                    "Apply weakness in area.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.",
                            ARG_WEAKNESS_AMP, "Weakness amplifier 0..4. Optional.")),
            new AnanFunctionDefinition(
                    FN_APPLY_PUSH_FIELD,
                    "Repel or drive away nearby players.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.",
                            ARG_HORIZONTAL_STRENGTH, "Horizontal force 0.1..3.0. Optional.",
                            ARG_VERTICAL_BOOST, "Vertical boost -1.0..1.0. Optional.")),
            new AnanFunctionDefinition(
                    FN_APPLY_PULL_FIELD,
                    "Attract nearby players toward caster.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.",
                            ARG_HORIZONTAL_STRENGTH, "Horizontal force 0.1..3.0. Optional.",
                            ARG_VERTICAL_BOOST, "Vertical boost -1.0..1.0. Optional.")),
            new AnanFunctionDefinition(
                    FN_APPLY_EXTINGUISH_FIELD,
                    "Extinguish burning players.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.")),
            new AnanFunctionDefinition(
                    FN_APPLY_DISPEL_NEGATIVE_FIELD,
                    "Dispel harmful effects.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.",
                            ARG_MAX_REMOVE_COUNT, "Max removed effects 1..16. Optional.")),
            new AnanFunctionDefinition(
                    FN_APPLY_DISPEL_POSITIVE_FIELD,
                    "Dispel beneficial effects.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.",
                            ARG_MAX_REMOVE_COUNT, "Max removed effects 1..16. Optional.")),
            new AnanFunctionDefinition(
                    FN_FORCE_WALK_FORWARD,
                    "Force affected players to walk forward.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.",
                            ARG_MOVE_SPEED, "Horizontal speed 0.02..0.6. Optional.")),
            new AnanFunctionDefinition(
                    FN_FORCE_STOP_MOVING,
                    "Force affected players to stop moving.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.")),
            new AnanFunctionDefinition(
                    FN_FORCE_LOOK_AT_CASTER,
                    "Force affected players to look at the caster.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.")),
            new AnanFunctionDefinition(
                    FN_FORCE_LOOK_DIRECTION,
                    "Force affected players to look toward a fixed direction.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.",
                            ARG_LOOK_YAW, "Yaw in degrees. Optional.",
                            ARG_LOOK_PITCH, "Pitch in degrees. Optional.")),
            new AnanFunctionDefinition(
                    FN_FORCE_JUMP,
                    "Force affected players to jump while controlled.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.")),
            new AnanFunctionDefinition(
                    FN_PREVENT_ATTACK,
                    "Prevent affected players from attacking during the field.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.")),
            new AnanFunctionDefinition(
                    FN_PREVENT_INTERACTION,
                    "Prevent affected players from interacting or breaking blocks during the field.",
                    params(
                            ARG_FIELD_RADIUS, "Radius in blocks. Optional.",
                            ARG_FIELD_DURATION_TICKS, "Total duration in ticks. Optional.")));

    private static final Map<String, Set<String>> ALLOWED_ARGS_BY_FUNCTION = Map.ofEntries(
            Map.entry(FN_APPLY_SLOW_FIELD, SLOW_ALLOWED_ARGS),
            Map.entry(FN_APPLY_NAUSEA_FIELD, NAUSEA_ALLOWED_ARGS),
            Map.entry(FN_APPLY_BLINDNESS_FIELD, BLINDNESS_ALLOWED_ARGS),
            Map.entry(FN_APPLY_WEAKNESS_FIELD, WEAKNESS_ALLOWED_ARGS),
            Map.entry(FN_APPLY_PUSH_FIELD, PUSH_PULL_ALLOWED_ARGS),
            Map.entry(FN_APPLY_PULL_FIELD, PUSH_PULL_ALLOWED_ARGS),
            Map.entry(FN_APPLY_EXTINGUISH_FIELD, Set.of(ARG_FIELD_RADIUS, ARG_FIELD_DURATION_TICKS)),
            Map.entry(FN_APPLY_DISPEL_NEGATIVE_FIELD, DISPEL_ALLOWED_ARGS),
            Map.entry(FN_APPLY_DISPEL_POSITIVE_FIELD, DISPEL_ALLOWED_ARGS),
            Map.entry(FN_FORCE_WALK_FORWARD, MOVE_ALLOWED_ARGS),
            Map.entry(FN_FORCE_STOP_MOVING, BASE_FIELD_ARGS),
            Map.entry(FN_FORCE_LOOK_AT_CASTER, BASE_FIELD_ARGS),
            Map.entry(FN_FORCE_LOOK_DIRECTION, LOOK_DIRECTION_ALLOWED_ARGS),
            Map.entry(FN_FORCE_JUMP, BASE_FIELD_ARGS),
            Map.entry(FN_PREVENT_ATTACK, BASE_FIELD_ARGS),
            Map.entry(FN_PREVENT_INTERACTION, BASE_FIELD_ARGS));

    private static final Set<String> SUPPORTED_FUNCTIONS = AVAILABLE_FUNCTIONS.stream()
            .map(AnanFunctionDefinition::name)
            .collect(Collectors.toUnmodifiableSet());

    private AnanFunctionBridge() {
    }

    public static List<AnanFunctionDefinition> getAvailableFunctions() {
        return AVAILABLE_FUNCTIONS;
    }

    public static AnanFunctionCall defaultSlowCall() {
        return new AnanFunctionCall(FN_APPLY_SLOW_FIELD, Map.of());
    }

    public static List<AnanFunctionCall> sanitizeFunctionCalls(List<AnanFunctionCall> calls) {
        List<AnanFunctionCall> out = new ArrayList<>();
        if (calls == null) {
            return out;
        }
        for (AnanFunctionCall call : calls) {
            if (call == null) {
                continue;
            }
            if (!isSupported(call.name())) {
                ManosabaMagic.LOGGER.debug("Anan function rejected: unsupported function '{}'", call.name());
                continue;
            }

            Map<String, String> safeArgs = sanitizeArgs(call.name(), call.args());
            out.add(new AnanFunctionCall(call.name(), safeArgs));
        }
        return out;
    }

    public static boolean isSupported(String functionName) {
        return SUPPORTED_FUNCTIONS.contains(functionName);
    }

    private static Map<String, String> sanitizeArgs(String functionName, Map<String, String> rawArgs) {
        if (rawArgs == null || rawArgs.isEmpty()) {
            return Map.of();
        }
        Set<String> allowed = ALLOWED_ARGS_BY_FUNCTION.getOrDefault(functionName, Set.of());
        if (allowed.isEmpty()) {
            return Map.of();
        }

        HashMap<String, String> out = new HashMap<>();
        for (Map.Entry<String, String> entry : rawArgs.entrySet()) {
            String key = entry.getKey();
            if (!allowed.contains(key)) {
                ManosabaMagic.LOGGER.debug(
                        "Anan function arg dropped: function='{}' arg='{}' is not in whitelist",
                        functionName, key);
                continue;
            }
            out.put(key, entry.getValue());
        }
        return Map.copyOf(out);
    }

    public static double getFieldRadius(AnanFunctionCall call) {
        return readDouble(call, ARG_FIELD_RADIUS, Config.ANAN_SERVER.aoeRadius.get(), 1.0D, 64.0D);
    }

    public static int getFieldDurationTicks(AnanFunctionCall call) {
        return readInt(call, ARG_FIELD_DURATION_TICKS, Config.ANAN_SERVER.fieldDurationTicks.get(), 1, 20 * 60);
    }

    public static boolean getAffectSelf() {
        return Config.ANAN_SERVER.affectSelf.get();
    }

    public static void applyPulse(Player target, Player caster, AnanFunctionCall call) {
        int duration = getFieldDurationTicks(call);
        switch (call.name()) {
            case FN_APPLY_SLOW_FIELD -> {
                int slowness = readInt(call, ARG_SLOWNESS_AMP, Config.ANAN_SERVER.disruptSlownessAmplifier.get(), 0, 4);
                target.addEffect(
                        new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, slowness, true, true, true));
            }
            case FN_APPLY_NAUSEA_FIELD -> {
                int nausea = readInt(call, ARG_NAUSEA_AMP, Config.ANAN_SERVER.disruptNauseaAmplifier.get(), 0, 2);
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, duration, nausea, true, true, true));
            }
            case FN_APPLY_BLINDNESS_FIELD ->
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, duration, 0, true, true, true));
            case FN_APPLY_WEAKNESS_FIELD -> {
                int weakness = readInt(call, ARG_WEAKNESS_AMP, 0, 0, 4);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, weakness, true, true, true));
            }
            case FN_APPLY_PUSH_FIELD -> applyRadialImpulse(target, caster, call, false);
            case FN_APPLY_PULL_FIELD -> applyRadialImpulse(target, caster, call, true);
            case FN_APPLY_EXTINGUISH_FIELD -> target.clearFire();
            case FN_APPLY_DISPEL_NEGATIVE_FIELD -> removeEffectsByCategory(target, MobEffectCategory.HARMFUL, call);
            case FN_APPLY_DISPEL_POSITIVE_FIELD -> removeEffectsByCategory(target, MobEffectCategory.BENEFICIAL, call);
            case FN_FORCE_WALK_FORWARD -> forceWalkForward(target, call);
            case FN_FORCE_STOP_MOVING -> forceStopMoving(target);
            case FN_FORCE_LOOK_AT_CASTER -> forceLookAtCaster(target, caster);
            case FN_FORCE_LOOK_DIRECTION -> forceLookDirection(target, call);
            case FN_FORCE_JUMP -> forceJump(target);
            case FN_PREVENT_ATTACK -> AnanInputControlState.preventAttack(target,
                    target.level().getGameTime() + duration);
            case FN_PREVENT_INTERACTION -> AnanInputControlState.preventInteraction(target,
                    target.level().getGameTime() + duration);
            default -> {
                // no-op
            }
        }
    }

    public static boolean isContinuousFunction(String functionName) {
        return FN_APPLY_PUSH_FIELD.equals(functionName)
                || FN_APPLY_PULL_FIELD.equals(functionName)
                || FN_FORCE_WALK_FORWARD.equals(functionName)
                || FN_FORCE_STOP_MOVING.equals(functionName)
                || FN_FORCE_LOOK_AT_CASTER.equals(functionName)
                || FN_FORCE_LOOK_DIRECTION.equals(functionName)
                || FN_FORCE_JUMP.equals(functionName);
    }

    public static boolean isInputControlFunction(String functionName) {
        return FN_FORCE_WALK_FORWARD.equals(functionName)
                || FN_FORCE_STOP_MOVING.equals(functionName)
                || FN_FORCE_LOOK_AT_CASTER.equals(functionName)
                || FN_FORCE_LOOK_DIRECTION.equals(functionName)
                || FN_FORCE_JUMP.equals(functionName)
                || FN_PREVENT_ATTACK.equals(functionName)
                || FN_PREVENT_INTERACTION.equals(functionName);
    }

    private static void applyRadialImpulse(Player target, Player caster, AnanFunctionCall call, boolean pull) {
        Vec3 offset = target.position().subtract(caster.position());
        double ox = offset.x;
        double oz = offset.z;
        double horizontalLen = Math.sqrt(ox * ox + oz * oz);
        if (horizontalLen <= 1e-6D) {
            if (target.getUUID().equals(caster.getUUID())) {
                // Avoid self-propulsion loop when affectSelf=true and target==caster.
                return;
            }
            Vec3 look = caster.getLookAngle();
            ox = look.x;
            oz = look.z;
            horizontalLen = Math.sqrt(ox * ox + oz * oz);
            if (horizontalLen <= 1e-6D) {
                return;
            }
        }

        double nx = ox / horizontalLen;
        double nz = oz / horizontalLen;
        if (pull) {
            nx = -nx;
            nz = -nz;
        }

        double horizontalStrength = readDouble(call, ARG_HORIZONTAL_STRENGTH, 0.7D, 0.1D, 3.0D);
        double verticalBoost = readDouble(call, ARG_VERTICAL_BOOST, pull ? 0.0D : 0.1D, -1.0D, 1.0D);
        double radius = getFieldRadius(call);
        double distance = Math.sqrt(target.distanceToSqr(caster));
        double t = radius > 1e-6D ? Math.max(0.0D, Math.min(1.0D, distance / radius)) : 1.0D;
        // Gentle falloff: center=1.0, edge=0.35.
        double distanceFactor = 1.0D - 0.65D * t;

        applyImpulse(target, new Vec3(
                nx * horizontalStrength * distanceFactor,
                verticalBoost * distanceFactor,
                nz * horizontalStrength * distanceFactor));
    }

    private static void applyImpulse(Player target, Vec3 impulse) {
        target.push(impulse.x, impulse.y, impulse.z);
        target.hurtMarked = true;
        if (target instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(target));
        }
    }

    private static void forceWalkForward(Player target, AnanFunctionCall call) {
        Vec3 look = target.getLookAngle();
        Vec3 horizontal = new Vec3(look.x, 0.0D, look.z);
        if (horizontal.lengthSqr() <= 1.0E-6D) {
            return;
        }

        double speed = readDouble(call, ARG_MOVE_SPEED, 0.22D, 0.02D, 0.6D);
        Vec3 current = target.getDeltaMovement();
        Vec3 next = horizontal.normalize().scale(speed).add(0.0D, current.y, 0.0D);
        setMotion(target, next);
    }

    private static void forceStopMoving(Player target) {
        Vec3 current = target.getDeltaMovement();
        double y = target.onGround() ? 0.0D : current.y;
        setMotion(target, new Vec3(0.0D, y, 0.0D));
    }

    private static void forceLookAtCaster(Player target, Player caster) {
        if (target instanceof ServerPlayer serverPlayer) {
            serverPlayer.lookAt(EntityAnchorArgument.Anchor.EYES, caster, EntityAnchorArgument.Anchor.EYES);
        }
    }

    private static void forceLookDirection(Player target, AnanFunctionCall call) {
        if (!(target instanceof ServerPlayer serverPlayer)) {
            return;
        }
        float yaw = (float) readDouble(call, ARG_LOOK_YAW, target.getYRot(), -180.0D, 180.0D);
        float pitch = (float) readDouble(call, ARG_LOOK_PITCH, target.getXRot(), -89.0D, 89.0D);
        Vec3 direction = directionFromYawPitch(yaw, pitch);
        serverPlayer.lookAt(EntityAnchorArgument.Anchor.EYES, serverPlayer.getEyePosition().add(direction.scale(8.0D)));
    }

    private static void forceJump(Player target) {
        if (!target.onGround()) {
            return;
        }
        target.jumpFromGround();
        target.hurtMarked = true;
        if (target instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(target));
        }
    }

    private static Vec3 directionFromYawPitch(float yaw, float pitch) {
        double yawRad = Math.toRadians(yaw);
        double pitchRad = Math.toRadians(pitch);
        double cosPitch = Math.cos(pitchRad);
        return new Vec3(
                -Math.sin(yawRad) * cosPitch,
                -Math.sin(pitchRad),
                Math.cos(yawRad) * cosPitch);
    }

    private static void setMotion(Player target, Vec3 motion) {
        target.setDeltaMovement(motion);
        target.hurtMarked = true;
        if (target instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(target));
        }
    }

    private static void removeEffectsByCategory(Player target, MobEffectCategory category, AnanFunctionCall call) {
        int maxRemove = readInt(call, ARG_MAX_REMOVE_COUNT, 16, 1, 16);
        Collection<MobEffectInstance> active = new ArrayList<>(target.getActiveEffects());
        int removed = 0;
        for (MobEffectInstance instance : active) {
            if (removed >= maxRemove) {
                break;
            }
            if (instance.getEffect().value().getCategory() != category) {
                continue;
            }
            if (target.removeEffect(instance.getEffect())) {
                removed++;
            }
        }
    }

    private static String readRaw(AnanFunctionCall call, String key) {
        if (call == null || call.args() == null) {
            return null;
        }
        return call.args().get(key);
    }

    private static int readInt(AnanFunctionCall call, String key, int defaultValue, int minValue, int maxValue) {
        String raw = readRaw(call, key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            return Math.max(minValue, Math.min(maxValue, value));
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }

    private static double readDouble(AnanFunctionCall call, String key, double defaultValue, double minValue,
            double maxValue) {
        String raw = readRaw(call, key);
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            double value = Double.parseDouble(raw.trim());
            return Math.max(minValue, Math.min(maxValue, value));
        } catch (NumberFormatException ignored) {
            return defaultValue;
        }
    }

    private static Map<String, String> params(String... keyAndMeaning) {
        if (keyAndMeaning.length % 2 != 0) {
            throw new IllegalArgumentException("params requires even number of entries");
        }
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        for (int i = 0; i < keyAndMeaning.length; i += 2) {
            out.put(keyAndMeaning[i], keyAndMeaning[i + 1]);
        }
        return Map.copyOf(out);
    }
}
