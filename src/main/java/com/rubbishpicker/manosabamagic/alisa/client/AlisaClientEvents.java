package com.rubbishpicker.manosabamagic.alisa.client;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.common.client.GenericClientState;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchFactorClientState;
import com.rubbishpicker.manosabamagic.alisa.network.payload.AlisaMagicKeyPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class AlisaClientEvents {
    private AlisaClientEvents() {
    }

    private static boolean wasMagicKeyDown = false;
    private static int holdTicks = 0;
    private static long localBlastCooldownEndTick = 0L;
    private static int localBlastCooldownDurationTicks = 0;

    private static void cancelHeldCast() {
        if (wasMagicKeyDown) {
            PacketDistributor.sendToServer(new AlisaMagicKeyPayload(false));
        }
        wasMagicKeyDown = false;
        holdTicks = 0;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.ALISA, "alisa")) {
            cancelHeldCast();
            localBlastCooldownDurationTicks = 0;
            localBlastCooldownEndTick = 0L;
            return;
        }
        if (KeyMappings.USE_MAGIC == null) {
            return;
        }
        if (mc.screen != null) {
            cancelHeldCast();
            return;
        }

        int stage = Mth.clamp(WitchFactorClientState.getStage(), 0, 5);
        long nowTick = mc.level.getGameTime();
        boolean blastStageUnlocked = stage >= Config.ALISA_SERVER.blastUnlockStage.get();
        boolean blastReady = nowTick >= localBlastCooldownEndTick;
        boolean showChargeParticles = blastStageUnlocked && blastReady;
        boolean magicKeyDown = KeyMappings.USE_MAGIC.isDown();
        int blastChargeTicks = scaledBlastCharge(stage);
        if (magicKeyDown) {
            if (showChargeParticles) {
                holdTicks++;
                spawnChargeParticles(mc, holdTicks, blastChargeTicks);
            } else {
                holdTicks = 0;
            }
        } else if (wasMagicKeyDown) {
            if (holdTicks >= blastChargeTicks && stage >= Config.ALISA_SERVER.blastUnlockStage.get()) {
                int cooldownTicks = scaledBlastCooldown(stage);
                if (cooldownTicks > 0) {
                    if (nowTick >= localBlastCooldownEndTick) {
                        localBlastCooldownEndTick = nowTick + cooldownTicks;
                        localBlastCooldownDurationTicks = cooldownTicks;
                    }
                }
            }
            holdTicks = 0;
        }

        if (magicKeyDown != wasMagicKeyDown) {
            PacketDistributor.sendToServer(new AlisaMagicKeyPayload(magicKeyDown));
            wasMagicKeyDown = magicKeyDown;
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
    }

    public static float getBlastChargeProgress(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            return 0.0f;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.ALISA, "alisa")) {
            return 0.0f;
        }

        int stage = Mth.clamp(WitchFactorClientState.getStage(), 0, 5);
        long nowTick = mc.level.getGameTime();
        boolean blastStageUnlocked = stage >= Config.ALISA_SERVER.blastUnlockStage.get();
        boolean blastReady = nowTick >= localBlastCooldownEndTick;
        if (!blastStageUnlocked || !blastReady || holdTicks <= 0) {
            return 0.0f;
        }

        int blastChargeTicks = scaledBlastCharge(stage);
        return Mth.clamp(holdTicks / (float) blastChargeTicks, 0.0f, 1.0f);
    }

    public static float getBlastCooldownProgress(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            return 0.0f;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.ALISA, "alisa")) {
            return 0.0f;
        }

        int cooldownTicks = Math.max(0, localBlastCooldownDurationTicks);
        if (cooldownTicks <= 0) {
            return 0.0f;
        }

        long remaining = localBlastCooldownEndTick - mc.level.getGameTime();
        if (remaining <= 0L) {
            return 0.0f;
        }

        return Mth.clamp(remaining / (float) cooldownTicks, 0.0f, 1.0f);
    }

    private static int scaledBlastCharge(int stage) {
        int base = Config.ALISA_SERVER.blastChargeTicks.get();
        double mul = Config.ALISA_SERVER.getStageChargeMul(stage);
        return Math.max(1, (int) Math.round(base * mul));
    }

    private static int scaledBlastCooldown(int stage) {
        int base = Config.ALISA_SERVER.blastCooldownTicks.get();
        double mul = Config.ALISA_SERVER.getStageCooldownMul(stage);
        return Math.max(0, (int) Math.round(base * mul));
    }

    private static void spawnChargeParticles(Minecraft mc, int holdTicks, int chargeThreshold) {
        if (mc.level == null || mc.player == null) {
            return;
        }

        float progress = Mth.clamp(holdTicks / (float) chargeThreshold, 0.0F, 1.0F);
        Vec3 look = mc.player.getLookAngle().normalize();
        Vec3 eye = mc.player.getEyePosition();
        Vec3 start = eye.add(look.scale(1.1));

        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        Vec3 right = look.cross(up);
        if (right.lengthSqr() < 1.0E-6) {
            right = new Vec3(1.0, 0.0, 0.0);
        }
        right = right.normalize();
        Vec3 forwardUp = right.cross(look).normalize();

        double length = 2.2 + progress * 7.5;
        int segments = 7 + (int) (progress * 12);
        double innerGap = 0.36; // Hollow center so aim point remains visible
        double spiralRadius = 0.38 + progress * 0.26;
        double turns = 1.2 + progress * 2.1;
        double phase = (mc.level.getGameTime() % 360) * 0.12;

        for (int i = 0; i <= segments; i++) {
            double t = i / (double) segments;
            Vec3 axisPoint = start.add(look.scale(length * t));
            double angle = t * Math.PI * 2.0 * turns + phase;
            double radius = innerGap + spiralRadius * t;
            Vec3 ringOffset = right.scale(Math.cos(angle) * radius).add(forwardUp.scale(Math.sin(angle) * radius));

            Vec3 p1 = axisPoint.add(ringOffset);
            Vec3 p2 = axisPoint.add(ringOffset.scale(-1.0));
            mc.level.addParticle(ParticleTypes.SMALL_FLAME, p1.x, p1.y, p1.z, 0.0, 0.004, 0.0);
            mc.level.addParticle(ParticleTypes.SMALL_FLAME, p2.x, p2.y, p2.z, 0.0, 0.004, 0.0);
            if (i % 2 == 0) {
                mc.level.addParticle(ParticleTypes.SMOKE, p1.x, p1.y, p1.z, 0.0, 0.002, 0.0);
            }
        }
    }
}
