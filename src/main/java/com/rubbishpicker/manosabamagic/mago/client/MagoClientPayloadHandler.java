package com.rubbishpicker.manosabamagic.mago.client;

import com.rubbishpicker.manosabamagic.mago.network.payload.MagoBlockedAuraSyncPayload;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoPlaySoundPayload;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoSyncPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class MagoClientPayloadHandler {
    private MagoClientPayloadHandler() {
    }

    public static void handleSyncOnMain(final MagoSyncPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            MagoClientState.setEntries(payload.entries());
            MagoClientState.setMimicVoiceEnabled(payload.mimicVoiceEnabled());
        });
    }

    public static void handleBlockedAuraSyncOnMain(final MagoBlockedAuraSyncPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> MagoClientState.setBlockedAuraSounds(payload.blockedSoundIds()));
    }

    public static void handlePlaySoundOnMain(final MagoPlaySoundPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return;
            }

            ResourceLocation id = ResourceLocation.tryParse(payload.soundId());
            if (id == null) {
                return;
            }

            var holder = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getHolder(id);
            if (holder.isEmpty()) {
                return;
            }

            mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                    holder.get().value(), SoundSource.PLAYERS, 1.0f, 1.0f, false);
        });
    }
}
