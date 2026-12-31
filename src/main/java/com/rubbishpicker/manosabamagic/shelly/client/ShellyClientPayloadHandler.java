package com.rubbishpicker.manosabamagic.shelly.client;

import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyDashStatePayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyExplosionEffectPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyShockwaveEffectPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ShellyClientPayloadHandler {
    private ShellyClientPayloadHandler() {
    }

    // Tag sync is now handled by CharacterRegistry

    public static void handleShockwaveEffectOnMain(final ShellyShockwaveEffectPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> ShellyClientEvents.addShockwaveEffect(payload));
    }

    public static void handleExplosionEffectOnMain(final ShellyExplosionEffectPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }

            double x = payload.x();
            double y = payload.y();
            double z = payload.z();

            // Play explosion sound
            mc.level.playLocalSound(x, y, z,
                    SoundEvents.GENERIC_EXPLODE.value(),
                    SoundSource.PLAYERS, 1.0f, 1.0f, false);
            ShellyClientEvents.addExplosionEffect(payload);
        });
    }

    public static void handleDashStateOnMain(final ShellyDashStatePayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            long gameTime = mc.level != null ? mc.level.getGameTime() : 0L;
            ShellyClientState.setDashAvailable(payload.dashAvailable());
            ShellyClientState.setDashRecovered(payload.dashRecovered());
            ShellyClientState.setDashCooldown(gameTime + payload.cooldownRemainingTicks(),
                    payload.cooldownDurationTicks());
        });
    }
}
